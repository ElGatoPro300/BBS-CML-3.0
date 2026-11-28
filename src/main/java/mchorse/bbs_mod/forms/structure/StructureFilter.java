package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.forms.forms.StructureForm;

/**
 * Pure domain filter evaluating reveal progress and normalized clip-box bounds
 * for structure cells without re-baking geometry.
 */
public final class StructureFilter
{
    public static final StructureFilter NONE = new StructureFilter(
        false, 1F, StructureForm.REVEAL_AXIS_Y,
        0F, 0F, 0F, 1F, 1F, 1F, 1F, 1F, 1F
    );

    private final boolean active;
    private final float revealProgress;
    private final int revealAxis;
    private final float minX;
    private final float minY;
    private final float minZ;
    private final float maxX;
    private final float maxY;
    private final float maxZ;
    private final float sizeX;
    private final float sizeY;
    private final float sizeZ;

    private StructureFilter(
        boolean active,
        float revealProgress,
        int revealAxis,
        float minX,
        float minY,
        float minZ,
        float maxX,
        float maxY,
        float maxZ,
        float sizeX,
        float sizeY,
        float sizeZ
    )
    {
        this.active = active;
        this.revealProgress = revealProgress;
        this.revealAxis = revealAxis;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
        this.sizeX = Math.max(1F, sizeX);
        this.sizeY = Math.max(1F, sizeY);
        this.sizeZ = Math.max(1F, sizeZ);
    }

    public static StructureFilter from(StructureForm form, int sizeX, int sizeY, int sizeZ)
    {
        float progress = clamp01(form.revealProgress.get());
        float minX = clamp01(form.clipMinX.get());
        float minY = clamp01(form.clipMinY.get());
        float minZ = clamp01(form.clipMinZ.get());
        float maxX = clamp01(form.clipMaxX.get());
        float maxY = clamp01(form.clipMaxY.get());
        float maxZ = clamp01(form.clipMaxZ.get());

        boolean active = progress < 0.9999F
            || minX > 0.0001F || minY > 0.0001F || minZ > 0.0001F
            || maxX < 0.9999F || maxY < 0.9999F || maxZ < 0.9999F;

        if (!active)
        {
            return NONE;
        }

        return new StructureFilter(
            true, progress, form.revealAxis.get(),
            minX, minY, minZ, maxX, maxY, maxZ,
            sizeX, sizeY, sizeZ
        );
    }

    public record DiscreteKey(
        boolean empty,
        int minBx,
        int maxBx,
        int minBy,
        int maxBy,
        int minBz,
        int maxBz,
        int axis,
        int revealCutoff
    )
    {}

    public boolean isActive()
    {
        return this.active;
    }

    public boolean isEmpty()
    {
        return this.active && (this.revealProgress <= 0.0001F
            || this.minX >= this.maxX
            || this.minY >= this.maxY
            || this.minZ >= this.maxZ);
    }

    public DiscreteKey discreteKey(int totalBlocks)
    {
        if (!this.active)
        {
            return null;
        }

        if (this.isEmpty())
        {
            return new DiscreteKey(true, 0, -1, 0, -1, 0, -1, this.revealAxis, 0);
        }

        int minBx = (int) Math.ceil(this.minX * this.sizeX - 0.5F);
        int maxBx = (int) Math.floor(this.maxX * this.sizeX - 0.5F);
        int minBy = (int) Math.ceil(this.minY * this.sizeY - 0.5F);
        int maxBy = (int) Math.floor(this.maxY * this.sizeY - 0.5F);
        int minBz = (int) Math.ceil(this.minZ * this.sizeZ - 0.5F);
        int maxBz = (int) Math.floor(this.maxZ * this.sizeZ - 0.5F);
        int cutoff;

        if (this.revealProgress >= 0.9999F)
        {
            cutoff = Integer.MAX_VALUE;
        }
        else
        {
            cutoff = switch (this.revealAxis)
            {
                case StructureForm.REVEAL_AXIS_X -> (int) Math.floor(this.revealProgress * this.sizeX - 0.5F);
                case StructureForm.REVEAL_AXIS_Z -> (int) Math.floor(this.revealProgress * this.sizeZ - 0.5F);
                case StructureForm.REVEAL_AXIS_ORDER -> (int) Math.floor(this.revealProgress * totalBlocks - 0.5F);
                default -> (int) Math.floor(this.revealProgress * this.sizeY - 0.5F);
            };
        }

        return new DiscreteKey(false, minBx, maxBx, minBy, maxBy, minBz, maxBz, this.revealAxis, cutoff);
    }

    public boolean testBlock(int bx, int by, int bz, int index, int total)
    {
        return this.test(bx + 0.5F, by + 0.5F, bz + 0.5F, index, total);
    }

    public boolean test(float cx, float cy, float cz, int index, int total)
    {
        if (!this.active)
        {
            return true;
        }

        if (this.revealProgress <= 0.0001F)
        {
            return false;
        }

        float nx = cx / this.sizeX;
        float ny = cy / this.sizeY;
        float nz = cz / this.sizeZ;

        if (nx < this.minX || nx > this.maxX || ny < this.minY || ny > this.maxY || nz < this.minZ || nz > this.maxZ)
        {
            return false;
        }

        if (this.revealProgress >= 0.9999F)
        {
            return true;
        }

        return switch (this.revealAxis)
        {
            case StructureForm.REVEAL_AXIS_X -> nx <= this.revealProgress;
            case StructureForm.REVEAL_AXIS_Z -> nz <= this.revealProgress;
            case StructureForm.REVEAL_AXIS_ORDER -> total <= 0 || ((index + 0.5F) / (float) total) <= this.revealProgress;
            default -> ny <= this.revealProgress;
        };
    }

    private static float clamp01(float value)
    {
        return Math.max(0F, Math.min(1F, value));
    }
}

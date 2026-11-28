package mchorse.bbs_mod.forms.forms.utils;

import mchorse.bbs_mod.forms.forms.BlockForm;

/**
 * Pure domain layout descriptor for {@link BlockForm} 3D grid repetition,
 * per-axis symmetric growth, spacing, and hollow shell mode.
 */
public final class BlockGridLayout
{
    public static final int MAX_AXIS = 64;
    public static final int MAX_CELLS = 16384;

    public static final BlockGridLayout SINGLE = new BlockGridLayout(1, 1, 1, false, false, false, 0F, false);

    public final int repeatX;
    public final int repeatY;
    public final int repeatZ;
    public final boolean symmetricX;
    public final boolean symmetricY;
    public final boolean symmetricZ;
    public final float spacing;
    public final boolean hollow;

    private BlockGridLayout(
        int repeatX,
        int repeatY,
        int repeatZ,
        boolean symmetricX,
        boolean symmetricY,
        boolean symmetricZ,
        float spacing,
        boolean hollow
    )
    {
        this.repeatX = repeatX;
        this.repeatY = repeatY;
        this.repeatZ = repeatZ;
        this.symmetricX = symmetricX;
        this.symmetricY = symmetricY;
        this.symmetricZ = symmetricZ;
        this.spacing = spacing;
        this.hollow = hollow;
    }

    public static BlockGridLayout from(BlockForm form)
    {
        int rx = clampAxis(form.repeatX.get());
        int ry = clampAxis(form.repeatY.get());
        int rz = clampAxis(form.repeatZ.get());

        if (rx == 1 && ry == 1 && rz == 1)
        {
            return SINGLE;
        }

        /* Enforce total cell budget safely so extreme combinations cannot stall rendering. */
        while ((long) rx * ry * rz > MAX_CELLS)
        {
            if (rx >= ry && rx >= rz && rx > 1)
            {
                rx -= 1;
            }
            else if (ry >= rz && ry > 1)
            {
                ry -= 1;
            }
            else if (rz > 1)
            {
                rz -= 1;
            }
            else
            {
                break;
            }
        }

        float spacing = Math.max(0F, Math.min(16F, form.repeatSpacing.get()));

        return new BlockGridLayout(
            rx, ry, rz,
            form.repeatSymmetricX.get(),
            form.repeatSymmetricY.get(),
            form.repeatSymmetricZ.get(),
            spacing,
            form.repeatHollow.get()
        );
    }

    public boolean isRepeated()
    {
        return this.repeatX > 1 || this.repeatY > 1 || this.repeatZ > 1;
    }

    public boolean hasTouchingNeighbors()
    {
        return this.spacing <= 0.0001F;
    }

    public boolean isOccupied(int x, int y, int z)
    {
        if (x < 0 || x >= this.repeatX || y < 0 || y >= this.repeatY || z < 0 || z >= this.repeatZ)
        {
            return false;
        }

        if (!this.hollow)
        {
            return true;
        }

        return x == 0 || x == this.repeatX - 1
            || y == 0 || y == this.repeatY - 1
            || z == 0 || z == this.repeatZ - 1;
    }

    public boolean isShellCell(int x, int y, int z)
    {
        return x == 0 || x == this.repeatX - 1
            || y == 0 || y == this.repeatY - 1
            || z == 0 || z == this.repeatZ - 1;
    }

    public float cellOffset(int index)
    {
        return index * (1F + this.spacing);
    }

    public float originOffsetX()
    {
        return this.symmetricX ? -(this.repeatX - 1) * (1F + this.spacing) * 0.5F : 0F;
    }

    public float originOffsetY()
    {
        return this.symmetricY ? -(this.repeatY - 1) * (1F + this.spacing) * 0.5F : 0F;
    }

    public float originOffsetZ()
    {
        return this.symmetricZ ? -(this.repeatZ - 1) * (1F + this.spacing) * 0.5F : 0F;
    }

    public float spanX()
    {
        return this.repeatX + (this.repeatX - 1) * this.spacing;
    }

    public float spanY()
    {
        return this.repeatY + (this.repeatY - 1) * this.spacing;
    }

    public float spanZ()
    {
        return this.repeatZ + (this.repeatZ - 1) * this.spacing;
    }

    public float maxSpan()
    {
        return Math.max(this.spanX(), Math.max(this.spanY(), this.spanZ()));
    }

    @Override
    public boolean equals(Object obj)
    {
        if (this == obj)
        {
            return true;
        }

        if (!(obj instanceof BlockGridLayout other))
        {
            return false;
        }

        return this.repeatX == other.repeatX
            && this.repeatY == other.repeatY
            && this.repeatZ == other.repeatZ
            && this.symmetricX == other.symmetricX
            && this.symmetricY == other.symmetricY
            && this.symmetricZ == other.symmetricZ
            && Float.compare(this.spacing, other.spacing) == 0
            && this.hollow == other.hollow;
    }

    @Override
    public int hashCode()
    {
        int result = this.repeatX;

        result = 31 * result + this.repeatY;
        result = 31 * result + this.repeatZ;
        result = 31 * result + (this.symmetricX ? 1 : 0);
        result = 31 * result + (this.symmetricY ? 1 : 0);
        result = 31 * result + (this.symmetricZ ? 1 : 0);
        result = 31 * result + Float.floatToIntBits(this.spacing);
        result = 31 * result + (this.hollow ? 1 : 0);

        return result;
    }

    private static int clampAxis(int value)
    {
        return Math.max(1, Math.min(MAX_AXIS, value));
    }
}

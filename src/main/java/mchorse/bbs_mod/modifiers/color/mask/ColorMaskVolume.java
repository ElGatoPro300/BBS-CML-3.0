package mchorse.bbs_mod.modifiers.color.mask;

/**
 * A mask volume: a shape placed in the space of a form. Position, rotation (degrees, XYZ), size (full extents) and
 * softness (the width of the inward fade in blocks, 0 for a hard edge, whatever the size) follow the conventions of the saved color
 * masks, so a volume in {@link ColorMaskSpace#MODEL} gives the same weights as the mask it was migrated from.
 *
 * <p>The rotation turns the volume around the pivot, a point given in the same units as the position and measured from
 * the centre of the volume (0 is the centre): the volume is placed, then turned around that point.</p>
 *
 * <p>In {@link ColorMaskSpace#WORLD} the numbers are blocks of the world, so the weight functions take world
 * coordinates; the adapter turns the view of the draw into them (see the render side).</p>
 *
 * <p>In {@link ColorMaskSpace#REPLAY} the numbers are blocks around the position of the replay named by {@code replay} (its uid, see
 * Replay#uid), and with {@code replayRotation} also turned with it; the adapter places that origin in the world, so the weights
 * are measured in the space of the replay. While the replay changes, {@code replayFrom} is the one it comes from and {@code replayMix}
 * how far the change has gone: the origin is the mix of the positions of both.</p>
 *
 * <p>In {@link ColorMaskSpace#FORM} the position is in fractions of the bounds of the form (0 is the centre) and the
 * size is a multiple of them (1 covers the whole form). With {@code anchorBottom} the bottom face of the volume, not
 * its centre, is placed at the vertical position. Pure Java, no allocation per point.</p>
 */
public record ColorMaskVolume(
    ColorMaskShape shape,
    ColorMaskSpace space,
    double positionX, double positionY, double positionZ,
    double rotationX, double rotationY, double rotationZ,
    double sizeX, double sizeY, double sizeZ,
    float softness,
    boolean anchorBottom,
    double pivotX, double pivotY, double pivotZ,
    String replay,
    boolean replayRotation,
    String replayFrom,
    float replayMix
)
{
    /** A volume on a replay that stays on it. */
    public ColorMaskVolume(
        ColorMaskShape shape, ColorMaskSpace space,
        double positionX, double positionY, double positionZ,
        double rotationX, double rotationY, double rotationZ,
        double sizeX, double sizeY, double sizeZ,
        float softness,
        boolean anchorBottom,
        double pivotX, double pivotY, double pivotZ,
        String replay,
        boolean replayRotation
    )
    {
        this(shape, space, positionX, positionY, positionZ, rotationX, rotationY, rotationZ, sizeX, sizeY, sizeZ, softness, anchorBottom, pivotX, pivotY, pivotZ, replay, replayRotation, "", 0F);
    }

    /** A volume that follows no replay. */
    public ColorMaskVolume(
        ColorMaskShape shape, ColorMaskSpace space,
        double positionX, double positionY, double positionZ,
        double rotationX, double rotationY, double rotationZ,
        double sizeX, double sizeY, double sizeZ,
        float softness,
        boolean anchorBottom,
        double pivotX, double pivotY, double pivotZ
    )
    {
        this(shape, space, positionX, positionY, positionZ, rotationX, rotationY, rotationZ, sizeX, sizeY, sizeZ, softness, anchorBottom, pivotX, pivotY, pivotZ, "", false, "", 0F);
    }

    /** A volume that turns around its own centre. */
    public ColorMaskVolume(
        ColorMaskShape shape, ColorMaskSpace space,
        double positionX, double positionY, double positionZ,
        double rotationX, double rotationY, double rotationZ,
        double sizeX, double sizeY, double sizeZ,
        float softness, boolean anchorBottom
    )
    {
        this(shape, space, positionX, positionY, positionZ, rotationX, rotationY, rotationZ, sizeX, sizeY, sizeZ, softness, anchorBottom, 0D, 0D, 0D);
    }

    /** A box that covers the whole form. */
    public static final ColorMaskVolume WHOLE_FORM = new ColorMaskVolume(
        ColorMaskShape.BOX, ColorMaskSpace.FORM, 0D, 0D, 0D, 0D, 0D, 0D, 1D, 1D, 1D, 0F, false
    );

    private static final double EMPTY = 1.0E-9D;

    /**
     * How much a volume in the FORM space grows past the bounds. The bounds touch the faces of the model that reach
     * them (the head of a player lies on the front and back of the box), and a surface exactly on the edge flips between
     * in and out with rounding, which shows as noise.
     */
    private static final double FORM_REACH = 1.001D;

    /** A form thinner than this (in blocks) is flat: a label, a billboard. */
    private static final double FLAT_DEPTH = 0.05D;

    /**
     * Where a volume stands once the bounds of the form are known: the centre and the half extents, in the posed
     * model-root space. {@code softHalfZ} is the depth the softness is measured against: the one of the volume, except
     * on a flat form (a label, a billboard), whose depth is a sliver that would fade the whole mask.
     */
    public record Frame(double centerX, double centerY, double centerZ, double halfX, double halfY, double halfZ, double pivotX, double pivotY, double pivotZ, double softHalfZ)
    {}

    public ColorMaskVolume
    {
        shape = shape == null ? ColorMaskShape.BOX : shape;
        space = space == null ? ColorMaskSpace.FORM : space;
        replay = replay == null ? "" : replay;
        replayFrom = replayFrom == null ? "" : replayFrom;
        replayMix = Float.isFinite(replayMix) ? Math.max(0F, Math.min(1F, replayMix)) : 0F;
        sizeX = Math.abs(sizeX);
        sizeY = Math.abs(sizeY);
        sizeZ = Math.abs(sizeZ);
        softness = Float.isFinite(softness) ? Math.max(0F, Math.min(1F, softness)) : 0F;
    }

    /**
     * @param bounds the bounds of the form, used only by {@link ColorMaskSpace#FORM}; {@code null} counts as
     *               {@link ColorBounds#UNIT}
     * @return 0 to 1; 0 for a volume with no size and for a point that is not finite
     */
    public float weight(double x, double y, double z, ColorBounds bounds)
    {
        return this.weight(x, y, z, bounds, null, false);
    }

    /**
     * The weight of a point when the image of a {@link ColorMaskShape#TEXTURE} volume is known: the edge weight times what the image
     * says at the point (its luminance times its alpha), on the front face of the box, as the shader reads it. A Texture volume with no
     * image weighs 0, as it does in the shader.
     *
     * @param image the image of this volume, or {@code null} when it has none
     */
    public float weight(double x, double y, double z, ColorBounds bounds, TextureWeight image)
    {
        return this.weight(x, y, z, bounds, image, true);
    }

    /** What an image says at a point of the front face of a volume, with the top at {@code v} 0: 0 to 1. */
    public interface TextureWeight
    {
        public float at(double u, double v);
    }

    private float weight(double x, double y, double z, ColorBounds bounds, TextureWeight image, boolean textured)
    {
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z))
        {
            return 0F;
        }

        Frame frame = this.frame(bounds);

        if (frame == null)
        {
            return 0F;
        }

        double centerX = frame.centerX();
        double centerY = frame.centerY();
        double centerZ = frame.centerZ();
        double halfX = frame.halfX();
        double halfY = frame.halfY();
        double halfZ = frame.halfZ();
        double pivotX = frame.pivotX();
        double pivotY = frame.pivotY();
        double pivotZ = frame.pivotZ();
        double px = x - centerX - pivotX;
        double py = y - centerY - pivotY;
        double pz = z - centerZ - pivotZ;

        /* Inverse of T * Rz * Ry * Rx * S: undo Z, Y, X, then scale. */
        double angle = Math.toRadians(this.rotationZ);
        double cosine = Math.cos(angle);
        double sine = Math.sin(angle);
        double previous = px;

        px = cosine * px + sine * py;
        py = -sine * previous + cosine * py;
        angle = Math.toRadians(this.rotationY);
        cosine = Math.cos(angle);
        sine = Math.sin(angle);
        previous = px;
        px = cosine * px - sine * pz;
        pz = sine * previous + cosine * pz;
        angle = Math.toRadians(this.rotationX);
        cosine = Math.cos(angle);
        sine = Math.sin(angle);
        previous = py;
        py = cosine * py + sine * pz;
        pz = -sine * previous + cosine * pz;
        px += pivotX;
        py += pivotY;
        pz += pivotZ;

        double radius = this.radius(px / halfX, py / halfY, pz / halfZ);
        float edge;

        if (this.softness == 0F)
        {
            edge = radius <= 1D ? 1F : 0F;
        }
        else
        {
            /* Softness is a width in blocks, measured inside the edge along each axis, so it looks the same at any size */
            double t = Math.max(0D, Math.min(1D, this.inside(px, py, pz, radius, halfX, halfY, frame.softHalfZ()) / this.softness));

            edge = (float) (t * t * (3D - 2D * t));
        }

        if (!textured || this.shape != ColorMaskShape.TEXTURE)
        {
            return edge;
        }

        if (image == null || edge <= 0F)
        {
            return 0F;
        }

        /* The image on the front face of the box: its top is +y */
        float sample = image.at(px / halfX * 0.5D + 0.5D, 0.5D - py / halfY * 0.5D);

        return edge * Math.max(0F, Math.min(1F, sample));
    }

    /**
     * @param bounds the bounds of the form, used only by {@link ColorMaskSpace#FORM}; {@code null} counts as
     *               {@link ColorBounds#UNIT}
     * @return where the volume stands, or {@code null} when it has no size or a value is not finite
     */
    public Frame frame(ColorBounds bounds)
    {
        if (!this.isFinite())
        {
            return null;
        }

        double centerX = this.positionX;
        double centerY = this.positionY;
        double centerZ = this.positionZ;
        double halfX = this.sizeX / 2D;
        double halfY = this.sizeY / 2D;
        double halfZ = this.sizeZ / 2D;
        double pivotX = this.pivotX;
        double pivotY = this.pivotY;
        double pivotZ = this.pivotZ;
        boolean flat = false;

        if (this.space == ColorMaskSpace.FORM)
        {
            ColorBounds box = bounds == null ? ColorBounds.UNIT : bounds;

            halfX *= box.sizeX() * FORM_REACH;
            halfY *= box.sizeY() * FORM_REACH;
            halfZ *= box.sizeZ() * FORM_REACH;
            centerX = (box.minX() + box.maxX()) / 2D + this.positionX * box.sizeX();
            centerY = this.anchorBottom ? box.minY() + this.positionY * box.sizeY() : (box.minY() + box.maxY()) / 2D + this.positionY * box.sizeY();
            centerZ = (box.minZ() + box.maxZ()) / 2D + this.positionZ * box.sizeZ();
            pivotX *= box.sizeX();
            pivotY *= box.sizeY();
            pivotZ *= box.sizeZ();
            flat = box.sizeZ() < FLAT_DEPTH;
        }

        if (this.anchorBottom)
        {
            centerY += halfY;
        }

        if (halfX < EMPTY || halfY < EMPTY || halfZ < EMPTY)
        {
            return null;
        }

        return new Frame(centerX, centerY, centerZ, halfX, halfY, halfZ, pivotX, pivotY, pivotZ, flat ? Math.max(halfZ, Math.max(halfX, halfY)) : halfZ);
    }

    /**
     * How far inside the edge a point is, in blocks. The box and the texture measure it to the nearest face along the
     * axes (so a thin side fades as wide as a long one), the ellipsoid along the ray from the centre; the triangle uses
     * its thinnest half extent.
     */
    private double inside(double px, double py, double pz, double radius, double halfX, double halfY, double halfZ)
    {
        switch (this.shape)
        {
            case ELLIPSOID:
                double length = Math.sqrt(px * px + py * py + pz * pz);

                return radius < 1.0E-9D ? Math.min(halfX, Math.min(halfY, halfZ)) : (1D - radius) * length / radius;
            case TRIANGLE:
                return (1D - radius) * Math.min(halfX, Math.min(halfY, halfZ));
            default:
                return Math.min(halfX - Math.abs(px), Math.min(halfY - Math.abs(py), halfZ - Math.abs(pz)));
        }
    }

    /**
     * Whether the volume can touch a box. Conservative: it tests the sphere that encloses the volume against the box
     * grown by {@code margin}, so a rotated or soft volume is never reported as missing when it meets it.
     *
     * @param bounds the bounds of the form, to place a volume in {@link ColorMaskSpace#FORM}; {@code null} counts as
     *               {@link ColorBounds#UNIT}
     * @param region the box to test against
     * @param margin how far the region is grown on every side
     */
    public boolean mayMeet(ColorBounds bounds, ColorBounds region, double margin)
    {
        Frame frame = this.frame(bounds);

        if (frame == null)
        {
            return false;
        }

        /* A volume fixed in the world, or on a replay, cannot be compared with the box of the form, which moves */
        if (this.space == ColorMaskSpace.WORLD || this.space == ColorMaskSpace.REPLAY)
        {
            return true;
        }

        ColorBounds box = region == null ? ColorBounds.UNIT : region;
        double reach = Math.sqrt(frame.halfX() * frame.halfX() + frame.halfY() * frame.halfY() + frame.halfZ() * frame.halfZ())
            + 2D * Math.sqrt(frame.pivotX() * frame.pivotX() + frame.pivotY() * frame.pivotY() + frame.pivotZ() * frame.pivotZ());
        double dx = Math.max(Math.max(box.minX() - margin - frame.centerX(), 0D), frame.centerX() - box.maxX() - margin);
        double dy = Math.max(Math.max(box.minY() - margin - frame.centerY(), 0D), frame.centerY() - box.maxY() - margin);
        double dz = Math.max(Math.max(box.minZ() - margin - frame.centerZ(), 0D), frame.centerZ() - box.maxZ() - margin);

        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    /** A value that is 1 on the surface of the shape in normalized coordinates and smaller inside. */
    private double radius(double x, double y, double z)
    {
        switch (this.shape)
        {
            case ELLIPSOID:
                return Math.sqrt(x * x + y * y + z * z);
            case TRIANGLE:
                /* Base on y = -1, sides through the apex (0, 1) and the corners (+-1, -1). */
                return Math.max(Math.max(-y, 2D * Math.abs(x) + y), Math.abs(z));
            default:
                return Math.max(Math.abs(x), Math.max(Math.abs(y), Math.abs(z)));
        }
    }

    private boolean isFinite()
    {
        return Double.isFinite(this.positionX) && Double.isFinite(this.positionY) && Double.isFinite(this.positionZ)
            && Double.isFinite(this.rotationX) && Double.isFinite(this.rotationY) && Double.isFinite(this.rotationZ)
            && Double.isFinite(this.sizeX) && Double.isFinite(this.sizeY) && Double.isFinite(this.sizeZ)
            && Double.isFinite(this.pivotX) && Double.isFinite(this.pivotY) && Double.isFinite(this.pivotZ);
    }
}

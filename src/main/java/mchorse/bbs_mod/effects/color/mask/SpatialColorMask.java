package mchorse.bbs_mod.effects.color.mask;

/** Shared model-root volume. Dimensions are full extents; rotation is XYZ in degrees. */
public record SpatialColorMask(boolean enabled, Shape shape, Vector position, Vector rotation, Vector size, float softness)
{
    public static final SpatialColorMask DISABLED = new SpatialColorMask(false, Shape.BOX,
        Vector.ZERO, Vector.ZERO, new Vector(1F, 1F, 1F), 0F);

    public SpatialColorMask
    {
        shape = shape == null ? Shape.BOX : shape;
        position = position == null ? Vector.ZERO : position;
        rotation = rotation == null ? Vector.ZERO : rotation;
        size = size == null ? new Vector(1F, 1F, 1F) : new Vector(Math.abs(size.x()), Math.abs(size.y()), Math.abs(size.z()));
        softness = Float.isFinite(softness) ? Math.max(0F, Math.min(1F, softness)) : 0F;
    }

    public enum Shape
    {
        BOX,
        ELLIPSOID
    }

    /** Immutable coordinates avoid exposing mutable vectors through Value snapshots. */
    public record Vector(float x, float y, float z)
    {
        public static final Vector ZERO = new Vector(0F, 0F, 0F);

        public Vector
        {
            x = Float.isFinite(x) ? x : 0F;
            y = Float.isFinite(y) ? y : 0F;
            z = Float.isFinite(z) ? z : 0F;
        }
    }
}

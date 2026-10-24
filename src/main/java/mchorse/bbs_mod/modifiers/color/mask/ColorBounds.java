package mchorse.bbs_mod.modifiers.color.mask;

/**
 * Box that encloses a form, in the posed model-root space, for masks measured in {@link ColorMaskSpace#FORM}.
 * Domain-pure: the adapter of each form supplies it.
 */
public record ColorBounds(double minX, double minY, double minZ, double maxX, double maxY, double maxZ)
{
    /** One block wide and deep and one block high, standing on the origin. */
    public static final ColorBounds UNIT = new ColorBounds(-0.5D, 0D, -0.5D, 0.5D, 1D, 0.5D);

    public double sizeX()
    {
        return this.maxX - this.minX;
    }

    public double sizeY()
    {
        return this.maxY - this.minY;
    }

    public double sizeZ()
    {
        return this.maxZ - this.minZ;
    }
}

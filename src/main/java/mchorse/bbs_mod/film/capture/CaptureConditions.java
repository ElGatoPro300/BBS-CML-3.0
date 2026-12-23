package mchorse.bbs_mod.film.capture;

/**
 * The area a mob capture looks at: a circle of {@code size} blocks of radius around an origin,
 * or a sphere when the height counts too. Pure maths on plain numbers, no game classes.
 */
public final class CaptureConditions
{
    public static final double MIN_SIZE = 16D;
    public static final double MAX_SIZE = 256D;

    public final double size;
    public final double originX;
    public final double originY;
    public final double originZ;
    public final boolean includeHeight;

    public CaptureConditions(double size, double originX, double originY, double originZ, boolean includeHeight)
    {
        this.size = Math.max(MIN_SIZE, Math.min(MAX_SIZE, size));
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        this.includeHeight = includeHeight;
    }

    /** The same area as a sphere, whether its height counts or not. */
    public CaptureConditions withHeight()
    {
        return new CaptureConditions(this.size, this.originX, this.originY, this.originZ, true);
    }

    /** Squared distance to the origin, flat unless the height counts. */
    public double distanceSq(double x, double y, double z)
    {
        double dx = x - this.originX;
        double dz = z - this.originZ;
        double dy = this.includeHeight ? y - this.originY : 0D;

        return dx * dx + dy * dy + dz * dz;
    }

    /** Whether a point is inside the area: its distance to the origin is at most the size. */
    public boolean contains(double x, double y, double z)
    {
        return this.distanceSq(x, y, z) <= this.size * this.size;
    }

    /** The distance to the origin in whole blocks, as the overlay shows it. */
    public int distanceBlocks(double x, double y, double z)
    {
        return (int) Math.round(Math.sqrt(this.distanceSq(x, y, z)));
    }
}

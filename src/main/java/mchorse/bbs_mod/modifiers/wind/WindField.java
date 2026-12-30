package mchorse.bbs_mod.modifiers.wind;

import org.joml.Vector3d;

/**
 * What the wind does at a place of the world and a moment. It keeps nothing: the same tick and the same place always give the same, in any order. Zero-UI.
 *
 * @param x     where it blows to, on the X axis of the world; with {@code z} it has a length of 1
 * @param z     the same on the Z axis
 * @param speed sways per second
 * @param gusts how much of its strength comes and goes, 0 to 1
 */
public record WindField(double x, double z, float speed, float gusts)
{
    private static final double TICKS = 20D;
    private static final double CYCLE = Math.PI * 2D;
    /** Blocks from one sway to the next one, along the wind. */
    private static final double WAVE = 9D;
    /** How big the spots are that sway a little before or after the others, in blocks. */
    private static final double SPOT = 1.3D;
    /** Blocks a gust measures, and how many sways it lasts. */
    private static final double GUST = 24D;
    private static final double GUST_SWAYS = 3D;

    /** @param degrees 0 is south (Z), 90 west, as the yaw of the game */
    public static WindField of(float degrees, float speed, float gusts)
    {
        double angle = Math.toRadians(degrees);

        return new WindField(-Math.sin(angle), Math.cos(angle), speed, Math.max(0F, Math.min(1F, gusts)));
    }

    /** A number from 0 to 1 that is always the same for a corner of the grid. */
    private static double corner(long x, long y, long z)
    {
        long hash = x * 0x9E3779B97F4A7C15L ^ y * 0xC2B2AE3D27D4EB4FL ^ z * 0x165667B19E3779F9L;

        hash = (hash ^ hash >>> 30) * 0xBF58476D1CE4E5B9L;
        hash = (hash ^ hash >>> 27) * 0x94D049BB133111EBL;

        return ((hash ^ hash >>> 31) >>> 11) * 0x1.0p-53D;
    }

    private static double smooth(double value)
    {
        return value * value * (3D - 2D * value);
    }

    private static double mix(double from, double to, double at)
    {
        return from + (to - from) * at;
    }

    /** A number from 0 to 1 that changes smoothly from one place to another. */
    private static double noise(double x, double y, double z)
    {
        long cellX = (long) Math.floor(x);
        long cellY = (long) Math.floor(y);
        long cellZ = (long) Math.floor(z);
        double atX = smooth(x - cellX);
        double atY = smooth(y - cellY);
        double atZ = smooth(z - cellZ);

        return mix(
            mix(mix(corner(cellX, cellY, cellZ), corner(cellX + 1, cellY, cellZ), atX), mix(corner(cellX, cellY + 1, cellZ), corner(cellX + 1, cellY + 1, cellZ), atX), atY),
            mix(mix(corner(cellX, cellY, cellZ + 1), corner(cellX + 1, cellY, cellZ + 1), atX), mix(corner(cellX, cellY + 1, cellZ + 1), corner(cellX + 1, cellY + 1, cellZ + 1), atX), atY),
            atZ
        );
    }

    /** @return the sways there have been at a place, which one after the other are the wave that goes with the wind */
    public double sways(double tick, Vector3d place)
    {
        return this.speed * tick / TICKS - this.along(place) / WAVE + noise(place.x / SPOT, place.y / SPOT, place.z / SPOT);
    }

    /** @return how strong the wind is at a place: 1 without gusts, and from 0 to 2 with all of them */
    public float gust(double tick, Vector3d place)
    {
        double at = this.speed * tick / TICKS / GUST_SWAYS - this.along(place) / GUST;

        return (float) (1D - this.gusts + this.gusts * 2D * noise(at, 0.5D, this.across(place) / GUST));
    }

    /** @return how much something leans with the wind, 0 to 1: it is pushed, so it never goes against it */
    public static float lean(double sways)
    {
        return (float) (0.5D + 0.35D * Math.sin(sways * CYCLE) + 0.15D * Math.sin(sways * CYCLE * 1.73D + 1D));
    }

    /** @return how much it leans to the side, -1 to 1 */
    public static float side(double sways)
    {
        return (float) Math.sin(sways * CYCLE * 0.83D + 2D);
    }

    private double along(Vector3d place)
    {
        return place.x * this.x + place.z * this.z;
    }

    private double across(Vector3d place)
    {
        return place.x * this.z - place.z * this.x;
    }
}

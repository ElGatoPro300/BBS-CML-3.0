package mchorse.bbs_mod.utils.keyframes.factories;

/**
 * Turns an interpolated number into the integer or long of a channel. The number is cut (the part after the point
 * is dropped), except when it is within {@link #SNAP} of a whole number: the interpolation computes with floats, so
 * a line between two integers gives {@code 20.999999} where the exact value is {@code 21}, and cutting that would
 * be off by one.
 */
public final class NumericCut
{
    /** How close to a whole number a value is taken as that number; far above float noise for runs of a few hundred ticks. */
    public static final double SNAP = 1e-4D;

    private NumericCut()
    {}

    public static int toInt(double value)
    {
        return (int) snap(value);
    }

    public static long toLong(double value)
    {
        return (long) snap(value);
    }

    private static double snap(double value)
    {
        double whole = Math.rint(value);

        return Math.abs(value - whole) < SNAP ? whole : value;
    }
}

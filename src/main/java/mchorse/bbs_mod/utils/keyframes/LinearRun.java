package mchorse.bbs_mod.utils.keyframes;

/**
 * The test that tells whether a value goes on along a straight line, so a run of samples that change by the same
 * step can be kept as the keyframe where it starts and the keyframe where it ends.
 */
public final class LinearRun
{
    /** How far, relative to the size of the value (at least 1), a sample may be from the line: only floating point noise. */
    public static final double TOLERANCE = 1e-6D;

    private LinearRun()
    {}

    /**
     * Whether the point {@code (tickC, valueC)} is on the line that goes through the points A and B, which are
     * earlier in time. A line that does not move (A and B hold the same value) is not a run: that case is a value
     * that stands still, and other code handles it.
     */
    public static boolean continues(double tickA, double valueA, double tickB, double valueB, double tickC, double valueC)
    {
        if (!(tickA < tickB && tickB < tickC) || valueA == valueB)
        {
            return false;
        }

        double predicted = valueB + (valueB - valueA) * (tickC - tickB) / (tickB - tickA);

        return Math.abs(valueC - predicted) <= TOLERANCE * Math.max(1D, Math.abs(valueC));
    }
}

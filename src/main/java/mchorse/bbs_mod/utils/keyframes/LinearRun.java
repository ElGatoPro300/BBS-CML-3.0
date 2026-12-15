package mchorse.bbs_mod.utils.keyframes;

/**
 * The test that tells whether a value goes on along a straight line, so a run of samples that change by the same
 * step can be kept as the keyframe where it starts and the keyframe where it ends.
 */
public final class LinearRun
{
    /** How far, relative to the size of the value (at least 1), a sample may be from the line: only floating point noise. */
    public static final double TOLERANCE = 1e-6D;

    /** The longest run of an integer or a long that is stretched; the proof of exactness walks the run, so it is cut here. */
    public static final int MAX_COUNTER_RUN = 256;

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

    /**
     * The step per tick, +1 or -1, when the three points are whole ticks that go on at exactly that step (the line of a
     * counter), or 0 when they are not. The proof that an integer channel gives these values back is up to the channel.
     */
    public static int unitStep(double tickA, long valueA, double tickB, long valueB, double tickC, long valueC)
    {
        if (!(tickA < tickB && tickB < tickC) || tickA != Math.rint(tickA) || tickB != Math.rint(tickB) || tickC != Math.rint(tickC))
        {
            return 0;
        }

        for (int step = -1; step <= 1; step += 2)
        {
            if (valueB - valueA == step * (long) (tickB - tickA) && valueC - valueB == step * (long) (tickC - tickB))
            {
                return step;
            }
        }

        return 0;
    }
}

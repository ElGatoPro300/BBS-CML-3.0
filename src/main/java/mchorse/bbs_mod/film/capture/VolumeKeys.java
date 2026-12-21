package mchorse.bbs_mod.film.capture;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns the volume a sound had at each tick into a volume for its clip and a few keyframes of a factor of it (the volume of the clip is the
 * loudest sample, the factor is the sample over it, so the factors stay up to 1). A sound that keeps its volume gives no keyframes. Pure Java.
 */
public final class VolumeKeys
{
    /** How far, in factor, a thinned line may be from a sample. */
    public static final float TOLERANCE = 0.02F;

    private VolumeKeys()
    {}

    /**
     * @param base the volume of the clip
     * @param animated whether the volume changes enough to need keyframes
     * @param ticks the tick of each keyframe, from the start of the clip
     * @param factors the factor of each keyframe
     */
    public record Curve(float base, boolean animated, int[] ticks, float[] factors)
    {}

    /** @return the volume and keyframes of the samples (one a tick, from the start of the clip), or null when there is nothing to hear */
    public static Curve fit(float[] samples, int count)
    {
        int length = Math.min(samples.length, count);
        float base = 0F;

        for (int i = 0; i < length; i++)
        {
            base = Math.max(base, samples[i]);
        }

        if (length == 0 || base <= 0F)
        {
            return null;
        }

        float[] factors = new float[length];
        boolean flat = true;

        for (int i = 0; i < length; i++)
        {
            factors[i] = samples[i] / base;
            flat &= 1F - factors[i] <= TOLERANCE;
        }

        if (flat)
        {
            return new Curve(base, false, new int[0], new float[0]);
        }

        boolean[] keep = new boolean[length];

        keep[0] = true;
        keep[length - 1] = true;
        thin(factors, 0, length - 1, keep);

        List<Integer> ticks = new ArrayList<>();

        for (int i = 0; i < length; i++)
        {
            if (keep[i])
            {
                ticks.add(i);
            }
        }

        int[] outTicks = new int[ticks.size()];
        float[] outFactors = new float[ticks.size()];

        for (int i = 0; i < outTicks.length; i++)
        {
            outTicks[i] = ticks.get(i);
            outFactors[i] = factors[outTicks[i]];
        }

        return new Curve(base, true, outTicks, outFactors);
    }

    /** Keeps the sample that is farthest from the line between two kept ones, if it is farther than the tolerance, and goes on on both sides. */
    private static void thin(float[] factors, int from, int to, boolean[] keep)
    {
        float worst = 0F;
        int at = -1;

        for (int i = from + 1; i < to; i++)
        {
            float line = factors[from] + (factors[to] - factors[from]) * (i - from) / (to - from);
            float error = Math.abs(factors[i] - line);

            if (error > worst)
            {
                worst = error;
                at = i;
            }
        }

        if (at >= 0 && worst > TOLERANCE)
        {
            keep[at] = true;
            thin(factors, from, at, keep);
            thin(factors, at, to, keep);
        }
    }
}

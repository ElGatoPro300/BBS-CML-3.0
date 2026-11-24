package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.function.DoublePredicate;

/**
 * Eases the opacity of a copy when it enters and when it leaves. The progress
 * is a function of the copy's age on the axis, so nothing is stored: a stopped
 * form keeps every factor, scrubbing and exports agree. A transition length of
 * 0 or less is off (factor 1). Zero-UI.
 */
public final class TrailTransition
{
    private TrailTransition()
    {
    }

    /** Factor of a fixed copy that was created {@code age} axis units ago. */
    public static double entry(double age, double length, IInterp curve)
    {
        return length <= 0D ? 1D : shape(curve, (age / length));
    }

    /**
     * Factor of a fixed copy that is dropped when its age reaches {@code life}:
     * it fades over the last {@code length} units and is 0 exactly when dropped.
     */
    public static double exit(double age, double life, double length, IInterp curve)
    {
        return length <= 0D ? 1D : shape(curve, (life - age) / length);
    }

    /** Both factors; a copy with a life shorter than twice the length takes both. */
    public static double factor(double age, double life, double length, IInterp entry, IInterp exit)
    {
        return entry(age, length, entry) * exit(age, life, length, exit);
    }

    /**
     * Factor on the opacity of every copy after the Trail was enabled or
     * disabled by a keyed {@code enabled}: the entry curve rises from the
     * moment it was enabled, the exit curve falls from the moment it was
     * disabled, both over {@code length} ticks. Without a change within the
     * length the factor is 1 (enabled) or 0 (disabled). Only the last change
     * counts. Sampling is bounded to 64 steps plus a bisection.
     *
     * @param enabledAt whether the Trail is enabled at a tick
     */
    public static double enabledFactor(DoublePredicate enabledAt, double now, double length, IInterp entry, IInterp exit)
    {
        boolean enabled = enabledAt.test(now);

        if (length <= 0D)
        {
            return enabled ? 1D : 0D;
        }

        double step = Math.max(0.5D, length / 64D);
        double later = now;

        for (double t = now - step; t > now - length - step; t -= step)
        {
            if (enabledAt.test(t) != enabled)
            {
                double low = t;
                double high = later;

                for (int i = 0; i < 8; i++)
                {
                    double mid = (low + high) / 2D;

                    if (enabledAt.test(mid) == enabled)
                    {
                        high = mid;
                    }
                    else
                    {
                        low = mid;
                    }
                }

                double since = now - high;

                return enabled ? entry(since, length, entry) : exit(since, length, length, exit);
            }

            later = t;
        }

        return enabled ? 1D : 0D;
    }

    /** The curve at a progress clamped to 0..1, clamped to 0..1 itself. */
    public static double shape(IInterp curve, double progress)
    {
        double p = Math.max(0D, Math.min(1D, progress));

        return Math.max(0D, Math.min(1D, curve.interpolate(0D, 1D, p)));
    }
}

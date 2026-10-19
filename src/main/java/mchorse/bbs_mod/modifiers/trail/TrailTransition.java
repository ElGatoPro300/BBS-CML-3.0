package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;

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

    private static double shape(IInterp curve, double progress)
    {
        double p = Math.max(0D, Math.min(1D, progress));

        return Math.max(0D, Math.min(1D, curve.interpolate(0D, 1D, p)));
    }
}

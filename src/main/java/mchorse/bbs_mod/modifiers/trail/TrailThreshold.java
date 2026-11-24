package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * Minimum travel before the copies of a Trail show: a copy is invisible while
 * the form has not moved {@code minDistance} blocks (of path) away from where
 * the copy is, and fades in over the next {@code fade} blocks (through the
 * entry curve). With {@code hideWhenStill} the distance is the path travelled
 * between the copy's time and now, so copies vanish again when the form stops;
 * without it the distance is the path travelled from the start of the Trail to
 * the copy's time, so once the form has moved enough they stay. A minimum of
 * 0 or less is off, except with {@code hideWhenStill}: then a tiny implicit
 * minimum ({@link #IMPLICIT_MIN}) applies, so the copies still hide while the
 * form is still. Zero-UI.
 *
 * @param minDistance blocks of path before a copy starts to show
 * @param fade        blocks over which it reaches full opacity (0 = a cut)
 * @param separation  the distance also counts how far the copy is set apart from the form by what is nested with the Trail
 *                    (the offset an Array gives it), not only the path the form travelled
 */
public record TrailThreshold(double minDistance, double fade, boolean hideWhenStill, boolean separation)
{
    public static final double DEFAULT_FADE = 0.25D;

    /** Blocks of path a copy needs to show when the minimum is 0 and the copies hide when the form is still. */
    public static final double IMPLICIT_MIN = 0.02D;

    public static final TrailThreshold OFF = new TrailThreshold(0D, DEFAULT_FADE, false);

    /** The path of the form is the only distance. */
    public TrailThreshold(double minDistance, double fade, boolean hideWhenStill)
    {
        this(minDistance, fade, hideWhenStill, false);
    }

    public boolean isOn()
    {
        return this.minDistance > 0D || this.hideWhenStill;
    }

    private double effectiveMin()
    {
        return this.minDistance > 0D ? this.minDistance : IMPLICIT_MIN;
    }

    /** Step (in time units) used to see whether the travelled distance of a copy is growing or shrinking. */
    private static final double LOOK = 0.25D;

    /**
     * Opacity factor of a copy. The copy is appearing when the distance it is
     * measured by is growing (the form starts moving) and leaving when it is
     * shrinking (the form stops): the entry curve shapes the first, the exit
     * curve the second.
     *
     * @param path      the path length axis of the form
     * @param first     first time the Trail existed
     * @param tick      the current time
     * @param time      the time the copy shows
     * @param timeShift how fast that time moves with the current one: 1 for a copy that follows
     *                  the form, 0 for a fixed copy
     */
    public double factor(TrailAxis path, double first, double tick, double time, double timeShift, IInterp entry, IInterp exit)
    {
        return this.factor(path, first, tick, time, timeShift, entry, exit, 0D);
    }

    /**
     * @param extra blocks the copy is set apart from the form besides the path (the offset of an Array); it is the same a moment ago
     */
    public double factor(TrailAxis path, double first, double tick, double time, double timeShift, IInterp entry, IInterp exit, double extra)
    {
        if (!this.isOn() || path == null)
        {
            return 1D;
        }

        double travelled = this.travelled(path, first, tick, time) + extra;
        double before = this.travelled(path, first, tick - LOOK, time - timeShift * LOOK) + extra;
        double progress = this.fade > 0D
            ? (travelled - this.effectiveMin()) / this.fade
            : (travelled >= this.effectiveMin() ? 1D : 0D);

        return TrailTransition.shape(travelled >= before ? entry : exit, progress);
    }

    private double travelled(TrailAxis path, double first, double tick, double time)
    {
        return this.hideWhenStill
            ? path.value(tick) - path.value(time)
            : path.value(time) - path.value(first);
    }
}

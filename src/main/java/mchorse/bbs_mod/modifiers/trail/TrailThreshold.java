package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * Minimum travel before the copies of a Trail show: a copy is invisible while
 * the form has not moved {@code minDistance} blocks (of path) away from where
 * the copy is, and fades in over the next {@code fade} blocks (through the
 * entry curve). With {@code hideWhenStill} the distance is the path travelled
 * between the copy\'s time and now, so copies vanish again when the form stops;
 * without it the distance is the path travelled from the start of the Trail to
 * the copy\'s time, so once the form has moved enough they stay. A minimum of
 * 0 or less is off. Zero-UI.
 *
 * @param minDistance blocks of path before a copy starts to show
 * @param fade        blocks over which it reaches full opacity (0 = a cut)
 */
public record TrailThreshold(double minDistance, double fade, boolean hideWhenStill)
{
    public static final double DEFAULT_FADE = 0.25D;

    public static final TrailThreshold OFF = new TrailThreshold(0D, DEFAULT_FADE, true);

    public boolean isOn()
    {
        return this.minDistance > 0D;
    }

    /**
     * Opacity factor of a copy.
     *
     * @param path  the path length axis of the form
     * @param first first time the Trail existed
     * @param tick  the current time
     * @param time  the time the copy shows
     */
    public double factor(TrailAxis path, double first, double tick, double time, IInterp curve)
    {
        if (!this.isOn() || path == null)
        {
            return 1D;
        }

        double travelled = this.hideWhenStill
            ? path.value(tick) - path.value(time)
            : path.value(time) - path.value(first);
        double progress = this.fade > 0D
            ? (travelled - this.minDistance) / this.fade
            : (travelled >= this.minDistance ? 1D : 0D);

        return TrailTransition.shape(curve, progress);
    }
}

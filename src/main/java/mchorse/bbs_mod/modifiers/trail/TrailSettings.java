package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolations;

/**
 * The basic parameters of a Trail resolved for one tick (keys and rules
 * already applied). Immutable.
 *
 * @param copies         copies besides the original (instances = copies + 1)
 * @param delay          ticks each copy lags behind the previous one (follow mode)
 * @param minOpacity     opacity of the last copy (0..1)
 * @param interpolation  key of {@code Interpolations.MAP} shaping the fade (linear by default)
 * @param reverseOpacity the oldest copies are the most opaque
 * @param freezeInterval ticks between snapshots in freeze mode (at most 0 disables freeze)
 * @param anchor         default anchor index of frozen copies ({@link TrailAnchor})
 * @param shadows        whether copies cast shadows (the base form always does)
 * @param fadeIn         ticks a copy takes to reach full opacity once it has a past
 * @param distanceSpacing copies are spaced on the path length instead of time
 * @param distance       path length between copies (distance spacing)
 * @param lookback       ticks a copy may reach back to in distance spacing; the history window there
 * @param transition     axis units fixed copies take to enter and to leave (0 = off)
 * @param entryCurve     curve of the entry progress
 * @param exitCurve      curve of the exit progress
 * @param opacityCurve  curve of the opacity along the copies, or {@code null} to use {@code interpolation}
 * @param threshold      minimum travel before copies show ({@link TrailThreshold#OFF} for none)
 * @param freezeMode     what a frozen copy keeps of its instant ({@link TrailFreezeMode} index; 0 = everything)
 * @param master         factor on the opacity of every copy (the fade after the Trail is enabled or disabled; 1 = steady)
 * @param maxLife        ticks a copy lives at most (a copy older than that is gone); 0 or less is no limit
 * @param lifeFade       ticks before the end of its life over which a copy fades out (0 = a cut)
 */
public record TrailSettings(
    int copies,
    double delay,
    double minOpacity,
    String interpolation,
    boolean reverseOpacity,
    double freezeInterval,
    int anchor,
    boolean shadows,
    double fadeIn,
    boolean distanceSpacing,
    double distance,
    double lookback,
    double transition,
    IInterp entryCurve,
    IInterp exitCurve,
    double master,
    TrailThreshold threshold,
    IInterp opacityCurve,
    int freezeMode,
    double maxLife,
    double lifeFade
)
{
    public static final double DEFAULT_LOOKBACK = 200D;

    public static final TrailSettings DEFAULT = new TrailSettings(4, 2D, 0.1D, "linear", false, 10D, 0, false, 4D);

    /** The settings as they were before the life of a copy could be limited: it has no limit. */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback,
        double transition,
        IInterp entryCurve,
        IInterp exitCurve,
        double master,
        TrailThreshold threshold,
        IInterp opacityCurve,
        int freezeMode
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, transition, entryCurve, exitCurve, master, threshold, opacityCurve, freezeMode, 0D, 0D
        );
    }

    /** The settings as they were before the freeze mode: a frozen copy keeps everything of its instant. */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback,
        double transition,
        IInterp entryCurve,
        IInterp exitCurve,
        double master,
        TrailThreshold threshold,
        IInterp opacityCurve
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, transition, entryCurve, exitCurve, master, threshold, opacityCurve, 0
        );
    }

    /** The opacity along the copies follows the named interpolation. */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback,
        double transition,
        IInterp entryCurve,
        IInterp exitCurve,
        double master,
        TrailThreshold threshold
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, transition, entryCurve, exitCurve, master, threshold, null
        );
    }

    /** No minimum travel (the threshold is off). */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback,
        double transition,
        IInterp entryCurve,
        IInterp exitCurve,
        double master
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, transition, entryCurve, exitCurve, master, TrailThreshold.OFF, null
        );
    }

    /** Steady Trail: no fade after being enabled or disabled. */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback,
        double transition,
        IInterp entryCurve,
        IInterp exitCurve
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, transition, entryCurve, exitCurve, 1D, TrailThreshold.OFF
        );
    }

    /** No transitions (linear curves, length 0). */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn,
        boolean distanceSpacing,
        double distance,
        double lookback
    )
    {
        this(
            copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn,
            distanceSpacing, distance, lookback, 0D, Interpolations.LINEAR, Interpolations.LINEAR
        );
    }

    /** Time spacing (the original behaviour). */
    public TrailSettings(
        int copies,
        double delay,
        double minOpacity,
        String interpolation,
        boolean reverseOpacity,
        double freezeInterval,
        int anchor,
        boolean shadows,
        double fadeIn
    )
    {
        this(copies, delay, minOpacity, interpolation, reverseOpacity, freezeInterval, anchor, shadows, fadeIn, false, 1D, DEFAULT_LOOKBACK);
    }

    /** The same settings spaced on time (where no path exists, like the form-editor preview). */
    public TrailSettings withTimeSpacing()
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, false, 1D, DEFAULT_LOOKBACK, this.transition, this.entryCurve, this.exitCurve, this.master, this.threshold, this.opacityCurve, this.freezeMode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with the transition of fixed copies. */
    public TrailSettings withTransition(double length, IInterp entry, IInterp exit)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback, length, entry, exit, this.master, this.threshold, this.opacityCurve, this.freezeMode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with a factor on the opacity of every copy. */
    public TrailSettings withMaster(double factor)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback,
            this.transition, this.entryCurve, this.exitCurve, factor, this.threshold, this.opacityCurve, this.freezeMode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with a minimum travel before the copies show. */
    public TrailSettings withThreshold(TrailThreshold value)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback,
            this.transition, this.entryCurve, this.exitCurve, this.master, value, this.opacityCurve, this.freezeMode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with the curve that gives each copy its opacity along the trail. */
    public TrailSettings withOpacityCurve(IInterp curve)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback,
            this.transition, this.entryCurve, this.exitCurve, this.master, this.threshold, curve, this.freezeMode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with what a frozen copy keeps of its instant. */
    public TrailSettings withFreezeMode(int mode)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback,
            this.transition, this.entryCurve, this.exitCurve, this.master, this.threshold, this.opacityCurve, mode, this.maxLife, this.lifeFade
        );
    }

    /** The same settings with the longest a copy lives, and a cut at the end of it. */
    public TrailSettings withMaxLife(double ticks)
    {
        return this.withMaxLife(ticks, 0D);
    }

    /**
     * The same settings with the longest a copy lives and the ticks before the end over which it fades out.
     */
    public TrailSettings withMaxLife(double ticks, double fade)
    {
        return new TrailSettings(
            this.copies, this.delay, this.minOpacity, this.interpolation, this.reverseOpacity, this.freezeInterval,
            this.anchor, this.shadows, this.fadeIn, this.distanceSpacing, this.distance, this.lookback,
            this.transition, this.entryCurve, this.exitCurve, this.master, this.threshold, this.opacityCurve, this.freezeMode, ticks, fade
        );
    }

    /** Axis units between sliding copies. */
    public double followSpacing()
    {
        return Math.max(0D, this.distanceSpacing ? this.distance : this.delay);
    }

    /** Axis units between fixed copies. */
    public double stampSpacing()
    {
        return Math.max(0D, this.distanceSpacing ? this.distance : this.freezeInterval);
    }

    /** Ticks the longest copy reaches back to in follow mode; the history window. */
    public double window()
    {
        if (this.distanceSpacing)
        {
            return Math.max(0D, this.lookback);
        }

        double follow = Math.max(0, this.copies) * Math.max(0D, this.delay);
        double freeze = this.freezeInterval > 0D ? Math.max(0, this.copies) * this.freezeInterval : 0D;

        return Math.max(follow, freeze);
    }
}

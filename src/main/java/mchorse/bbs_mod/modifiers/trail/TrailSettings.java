package mchorse.bbs_mod.modifiers.trail;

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
    double lookback
)
{
    public static final double DEFAULT_LOOKBACK = 200D;

    public static final TrailSettings DEFAULT = new TrailSettings(4, 2D, 0.1D, "linear", false, 10D, 0, false, 4D);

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
            this.anchor, this.shadows, this.fadeIn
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

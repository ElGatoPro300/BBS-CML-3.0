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
    double fadeIn
)
{
    public static final TrailSettings DEFAULT = new TrailSettings(4, 2D, 0.1D, "linear", false, 10D, 0, false, 4D);

    /** Ticks the longest copy reaches back to in follow mode; the history window. */
    public double window()
    {
        double follow = Math.max(0, this.copies) * Math.max(0D, this.delay);
        double freeze = this.freezeInterval > 0D ? Math.max(0, this.copies) * this.freezeInterval : 0D;

        return Math.max(follow, freeze);
    }
}

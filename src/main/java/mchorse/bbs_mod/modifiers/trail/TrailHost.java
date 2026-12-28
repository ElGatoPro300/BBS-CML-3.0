package mchorse.bbs_mod.modifiers.trail;

/**
 * What the planner needs from the host that evaluates the Trail: what every generator needs
 * ({@link CopyHost}) and the keyed freeze switch.
 */
public interface TrailHost extends CopyHost
{
    /** Whether freeze mode is on at an instant (keyed, held between keys). */
    boolean freezeAt(double time);

    /** The axis copies are spaced on; plain time unless the host tabulates a warped time or a path. */
    default TrailAxis axis()
    {
        return TrailAxis.IDENTITY;
    }

    /**
     * The path length the form has travelled, for the minimum-travel threshold
     * (independent of the axis the copies are spaced on); {@code null} when
     * there is no path (the threshold is then ignored).
     */
    default TrailAxis pathAxis()
    {
        return null;
    }

    /** What the copies that hide when nothing moves go by: the path of the form, or the way of its limbs. Only the way between two times is known. */
    default TrailAxis travelAxis()
    {
        return this.pathAxis();
    }


    /** The most the copies that follow the form get apart from each other, or {@code null} for no limit. Not for Distance spacing, nor for frozen copies. */
    default CopySeparation separation()
    {
        return null;
    }

    /** How much further behind all the copies that follow the form are, in ticks: the first one is this and its delay behind. */
    default double gap()
    {
        return 0D;
    }

    /**
     * How much of its way behind a copy that follows the form is, 0 to 1. At 0 it is on the form.
     *
     * @param tick the time the copies start from
     * @param lag  how far behind it is with all of it, in ticks
     */
    default double away(double tick, double lag)
    {
        return 1D;
    }
}

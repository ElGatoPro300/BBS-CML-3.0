package mchorse.bbs_mod.modifiers.trail;

import mchorse.bbs_mod.modifiers.instances.InstanceContext;

import java.util.List;

/**
 * One instance of a Trail at a tick: the original (index 0) or a copy. For
 * nested Trails it is the composition of one instance per Trail.
 *
 * @param time    the time the instance shows (the tick for the original)
 * @param frozen  a snapshot taken in freeze mode (otherwise it follows the form with a delay)
 * @param visible the form existed at {@code time}; hidden copies are not drawn
 * @param alpha   final opacity (curve, rules and fade-in applied)
 * @param anchor  index of the {@link TrailAnchor} (frozen copies)
 * @param context the instance context the modifiers after the Trail see
 * @param ages    ticks each Trail of the nesting (outermost first) moved this instance back; empty for a single Trail
 */
public record TrailInstance(
    int index,
    boolean frozen,
    double time,
    boolean visible,
    double alpha,
    boolean shadow,
    int anchor,
    double offsetX,
    double offsetY,
    double offsetZ,
    double scaleX,
    double scaleY,
    double scaleZ,
    InstanceContext context,
    List<Double> ages
)
{
    public TrailInstance(
        int index,
        boolean frozen,
        double time,
        boolean visible,
        double alpha,
        boolean shadow,
        int anchor,
        double offsetX,
        double offsetY,
        double offsetZ,
        double scaleX,
        double scaleY,
        double scaleZ,
        InstanceContext context
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, List.of());
    }

    public TrailAnchor getAnchor()
    {
        return TrailAnchor.fromIndex(this.anchor);
    }
}

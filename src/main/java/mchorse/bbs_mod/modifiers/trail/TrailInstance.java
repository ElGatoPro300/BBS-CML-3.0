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
 * @param limbs    per-bone transform changes of the copy ({@link TrailLimbDeltas#NONE} for none)
 * @param rotation rotation and pivot of the copy ({@link TrailRotation#NONE} for none)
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
    List<Double> ages,
    TrailRotation rotation,
    TrailLimbDeltas limbs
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
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, List.of(), TrailRotation.NONE, TrailLimbDeltas.NONE);
    }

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
        InstanceContext context,
        List<Double> ages
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, TrailRotation.NONE, TrailLimbDeltas.NONE);
    }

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
        InstanceContext context,
        List<Double> ages,
        TrailRotation rotation
    )
    {
        this(index, frozen, time, visible, alpha, shadow, anchor, offsetX, offsetY, offsetZ, scaleX, scaleY, scaleZ, context, ages, rotation, TrailLimbDeltas.NONE);
    }

    /** Whether the copy needs a rotation, scale or pivot on top of its position. */
    public boolean hasLocalTransform()
    {
        return this.scaleX != 1D || this.scaleY != 1D || this.scaleZ != 1D || this.rotation.isRotated();
    }

    public TrailAnchor getAnchor()
    {
        return TrailAnchor.fromIndex(this.anchor);
    }
}

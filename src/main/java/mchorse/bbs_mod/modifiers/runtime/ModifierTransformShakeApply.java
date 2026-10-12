package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * Applies Shake-style axis offsets onto a {@link Transform} according to a
 * component mask / weights, using sequential local-frame composition (4l).
 * Domain-pure.
 */
public final class ModifierTransformShakeApply
{
    private ModifierTransformShakeApply()
    {
    }

    public static void apply(
        Transform transform,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty,
        float dx,
        float dy,
        float dz
    )
    {
        if (transform == null || mask == null)
        {
            return;
        }

        Transform delta = new Transform();

        ModifierTransformCompose.writeShakeDelta(delta, mask, defaultsWhenEmpty, dx, dy, dz);
        ModifierTransformCompose.composeLocal(transform, delta);
    }

    public static void apply(
        Transform transform,
        ToDoubleFunction<String> weightOf,
        float dx,
        float dy,
        float dz
    )
    {
        if (transform == null || weightOf == null)
        {
            return;
        }

        Transform delta = new Transform();

        ModifierTransformCompose.writeShakeDelta(delta, weightOf, dx, dy, dz);
        ModifierTransformCompose.composeLocal(transform, delta);
    }
}

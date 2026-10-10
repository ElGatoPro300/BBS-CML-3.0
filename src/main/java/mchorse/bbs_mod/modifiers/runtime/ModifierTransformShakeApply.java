package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Set;

/**
 * Applies Shake-style axis offsets onto a {@link Transform} according to a
 * component mask. Domain-pure (no engine imports).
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

        Set<String> selected = mask.effectiveSelected(defaultsWhenEmpty);

        if (selected.isEmpty())
        {
            return;
        }

        if (selected.contains(ModifierTransformComponent.TRANSLATE_X.id))
        {
            transform.translate.x += dx;
        }

        if (selected.contains(ModifierTransformComponent.TRANSLATE_Y.id))
        {
            transform.translate.y += dy;
        }

        if (selected.contains(ModifierTransformComponent.TRANSLATE_Z.id))
        {
            transform.translate.z += dz;
        }

        float rx = selected.contains(ModifierTransformComponent.ROTATE_X.id) ? dx : 0F;
        float ry = selected.contains(ModifierTransformComponent.ROTATE_Y.id) ? dy : 0F;
        float rz = selected.contains(ModifierTransformComponent.ROTATE_Z.id) ? dz : 0F;

        if (rx != 0F || ry != 0F || rz != 0F)
        {
            Transform delta = new Transform();

            delta.rotate.set(rx, ry, rz);
            transform.addRotation(delta);
        }

        if (selected.contains(ModifierTransformComponent.SCALE_X.id))
        {
            transform.scale.x += dx;
        }

        if (selected.contains(ModifierTransformComponent.SCALE_Y.id))
        {
            transform.scale.y += dy;
        }

        if (selected.contains(ModifierTransformComponent.SCALE_Z.id))
        {
            transform.scale.z += dz;
        }

        if (selected.contains(ModifierTransformComponent.PIVOT_X.id))
        {
            transform.pivot.x += dx;
        }

        if (selected.contains(ModifierTransformComponent.PIVOT_Y.id))
        {
            transform.pivot.y += dy;
        }

        if (selected.contains(ModifierTransformComponent.PIVOT_Z.id))
        {
            transform.pivot.z += dz;
        }
    }
}

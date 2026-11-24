package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Transform;
import mchorse.bbs_mod.utils.pose.Transform.RotationMode;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.List;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Sequential (Blender-style) transform composition for DATA modifiers (4l).
 * Each delta is applied in the <em>running</em> local frame so stack order can
 * matter. Domain-pure (no engine imports beyond JOML already used by
 * {@link Transform}).
 */
public final class ModifierTransformCompose
{
    private ModifierTransformCompose()
    {
    }

    /**
     * Compose {@code delta} onto {@code running}: local-space translate, then
     * non-commutative rotation (quaternion mul), then scale multiply. Pivot
     * deltas are added in parent space (no pre-rotate) to avoid compounding
     * orbital leverage on every step.
     */
    public static void composeLocal(Transform running, Transform delta)
    {
        if (running == null || delta == null)
        {
            return;
        }

        Vector3f localTranslate = new Vector3f(delta.translate);

        running.createRotation().transform(localTranslate);
        running.translate.add(localTranslate);

        if (hasRotation(delta))
        {
            Quaternionf composed = running.createRotation();

            composed.mul(delta.createRotation());
            running.quat.set(composed);
            running.rotationMode = RotationMode.QUATERNION;
            /* Keep Euler in sync for Cubic Model.applyPose (reads rotate only). */
            Matrices.toCompatibleEulerZYXRadians(composed, running.rotate, running.rotate);
        }

        running.scale.mul(delta.scale);
        running.pivot.add(delta.pivot);
    }

    /**
     * Fills {@code deltaOut} from a Shake sample using boolean mask selection
     * (selected → weight 1, else 0). Prefer {@link #writeShakeDelta(Transform,
     * ToDoubleFunction, float, float, float)} when keyed weights are available.
     */
    public static void writeShakeDelta(
        Transform deltaOut,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty,
        float dx,
        float dy,
        float dz
    )
    {
        if (mask == null)
        {
            if (deltaOut != null)
            {
                deltaOut.identity();
            }

            return;
        }

        Set<String> selected = mask.effectiveSelected(defaultsWhenEmpty);

        writeShakeDelta(deltaOut, (id) -> selected.contains(id) ? 1D : 0D, dx, dy, dz);
    }

    /**
     * Fills {@code deltaOut} (identity first) from a Shake-style sample scaled
     * by per-component weights (0…1). Scale channels use {@code 1 + sample * w}
     * so {@link #composeLocal} multiply approximates small additive noise.
     */
    public static void writeShakeDelta(
        Transform deltaOut,
        ToDoubleFunction<String> weightOf,
        float dx,
        float dy,
        float dz
    )
    {
        if (deltaOut == null)
        {
            return;
        }

        deltaOut.identity();

        if (weightOf == null)
        {
            return;
        }

        float wx = (float) weightOf.applyAsDouble(ModifierTransformComponent.TRANSLATE_X.id);
        float wy = (float) weightOf.applyAsDouble(ModifierTransformComponent.TRANSLATE_Y.id);
        float wz = (float) weightOf.applyAsDouble(ModifierTransformComponent.TRANSLATE_Z.id);

        deltaOut.translate.x = dx * wx;
        deltaOut.translate.y = dy * wy;
        deltaOut.translate.z = dz * wz;

        float rx = dx * (float) weightOf.applyAsDouble(ModifierTransformComponent.ROTATE_X.id);
        float ry = dy * (float) weightOf.applyAsDouble(ModifierTransformComponent.ROTATE_Y.id);
        float rz = dz * (float) weightOf.applyAsDouble(ModifierTransformComponent.ROTATE_Z.id);

        deltaOut.rotate.set(rx, ry, rz);
        deltaOut.rotationMode = RotationMode.EULER;

        deltaOut.scale.x = 1F + dx * (float) weightOf.applyAsDouble(ModifierTransformComponent.SCALE_X.id);
        deltaOut.scale.y = 1F + dy * (float) weightOf.applyAsDouble(ModifierTransformComponent.SCALE_Y.id);
        deltaOut.scale.z = 1F + dz * (float) weightOf.applyAsDouble(ModifierTransformComponent.SCALE_Z.id);

        deltaOut.pivot.x = dx * (float) weightOf.applyAsDouble(ModifierTransformComponent.PIVOT_X.id);
        deltaOut.pivot.y = dy * (float) weightOf.applyAsDouble(ModifierTransformComponent.PIVOT_Y.id);
        deltaOut.pivot.z = dz * (float) weightOf.applyAsDouble(ModifierTransformComponent.PIVOT_Z.id);
    }

    private static boolean hasRotation(Transform delta)
    {
        if (delta.rotationMode == RotationMode.QUATERNION)
        {
            return delta.quat.x != 0F || delta.quat.y != 0F || delta.quat.z != 0F
                || Math.abs(delta.quat.w - 1F) > 1.0E-6F;
        }

        return delta.rotate.x != 0F || delta.rotate.y != 0F || delta.rotate.z != 0F;
    }
}

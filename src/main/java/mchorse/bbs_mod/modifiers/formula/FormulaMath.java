package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.runtime.ModifierTransformShakeApply;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.function.ToDoubleFunction;

/**
 * The two operations of the Math and Replace modifiers on a {@link Transform}, the only place in which they differ.
 * <ul>
 *   <li>{@link #add}: the Shake's operation. The values of the three axes are the {@code dx dy dz} of a Shake sample, composed in the
 *       running local frame by the weight of each component ({@link ModifierTransformShakeApply}).</li>
 *   <li>{@link #replace}: the value of each selected component becomes the value of the formula, mixed with the base value by the
 *       weight of that component (0 keeps the base, 1 is the value). Rotation is in degrees, as in the editors.</li>
 * </ul>
 * The weight of a component is the one of the mask, already multiplied by the strength of the target (envelope and scope). Pure maths.
 */
public final class FormulaMath
{
    /** The value of an axis of a formula for a base value (see {@link FormulaEvaluation#value}). */
    @FunctionalInterface
    public interface Values
    {
        double value(int axis, double base);
    }

    private FormulaMath()
    {
    }

    /** Adds the formula to the transform, as the Shake adds its sample. */
    public static void add(Transform transform, ToDoubleFunction<String> weightOf, Values values)
    {
        if (transform == null || weightOf == null || values == null)
        {
            return;
        }

        /* The Shake's sample has no base: var.value reads 0 in an addition */
        ModifierTransformShakeApply.apply(
            transform, weightOf, (float) values.value(0, 0D), (float) values.value(1, 0D), (float) values.value(2, 0D)
        );
    }

    /** Sets the selected components of the transform to the formula, by the weight of each one. */
    public static void replace(Transform transform, ToDoubleFunction<String> weightOf, Values values)
    {
        if (transform == null || weightOf == null || values == null)
        {
            return;
        }

        for (int axis = 0; axis < 3; axis++)
        {
            double wt = weightOf.applyAsDouble(ModifierTransformComponent.valueOf("TRANSLATE_" + "XYZ".charAt(axis)).id);
            double wr = weightOf.applyAsDouble(ModifierTransformComponent.valueOf("ROTATE_" + "XYZ".charAt(axis)).id);
            double ws = weightOf.applyAsDouble(ModifierTransformComponent.valueOf("SCALE_" + "XYZ".charAt(axis)).id);
            double wp = weightOf.applyAsDouble(ModifierTransformComponent.valueOf("PIVOT_" + "XYZ".charAt(axis)).id);

            if (wt > 0D)
            {
                transform.translate.setComponent(axis, mix(transform.translate.get(axis), values, axis, wt));
            }

            if (ws > 0D)
            {
                transform.scale.setComponent(axis, mix(transform.scale.get(axis), values, axis, ws));
            }

            if (wp > 0D)
            {
                transform.pivot.setComponent(axis, mix(transform.pivot.get(axis), values, axis, wp));
            }

            if (wr > 0D)
            {
                /* The base is read as Euler angles (converted from the quaternion when that is the mode) and written back as Euler */
                Vector3f euler = transform.getEulerRotation(new Vector3f());
                double degrees = MathUtils.toDeg(euler.get(axis));

                euler.setComponent(axis, MathUtils.toRad((float) mixValue(degrees, values, axis, wr)));
                transform.rotate.set(euler);
                transform.rotationMode = Transform.RotationMode.EULER;
            }
        }
    }

    private static float mix(float base, Values values, int axis, double weight)
    {
        return (float) mixValue(base, values, axis, weight);
    }

    private static double mixValue(double base, Values values, int axis, double weight)
    {
        double clamped = Math.max(0D, Math.min(1D, weight));

        return base + (values.value(axis, base) - base) * clamped;
    }
}

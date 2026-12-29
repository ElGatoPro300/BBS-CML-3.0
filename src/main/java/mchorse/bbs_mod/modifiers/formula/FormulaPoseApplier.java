package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.formula.FormulaMath.Values;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.PoseReach;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.function.ToDoubleFunction;

/**
 * What a Math or Replace modifier does at each target of the pose walk (a form transform, a body-part transform, the bones of a
 * pose), shaped like the Shake's applier: the switch, the envelope, the Form and Limb scope strengths, the weight of each target and
 * the weight of each component of the mask, and then one operation on the transform ({@link FormulaMath}). The formula is evaluated
 * once per target and the result is asked for the axes of the components. The walk itself only asks the modifier to apply.
 */
public final class FormulaPoseApplier
{
    /** What the modifier does with the value of its formula at a component. */
    public enum Operation
    {
        /** Math: composed onto the base like the Shake's sample. */
        ADD,
        /** Replace: the base becomes the value, by weight. */
        REPLACE
    }

    private FormulaPoseApplier()
    {
    }

    public static void apply(AxisModifier modifier, Operation operation, PoseTarget target, ModifierEnv env)
    {
        /* The replay pose bindings go first and are independent of the Form and Limb scopes, as the Shake's */
        FormulaBindingApplier.applyPose(modifier, operation, target.pose(), target.positionPath(), env);

        PoseReach reach = PoseReach.of(modifier, target, env);

        if (reach == null)
        {
            return;
        }

        /* Once per target: the variables of the tick and the instance, and the formula (or the two around the tick) */
        Values evaluation = modifier.evaluation(env);
        ToDoubleFunction<String> mask = ModifierComponentMaskWeights.resolver(
            env.keyContext(), env.maps(), modifier.instanceId.get(), env.tick(), modifier.componentMask, defaults(modifier)
        );

        if (reach.form() > 0F)
        {
            operate(operation, target.formTransform(), mask, evaluation, reach.form());
        }

        PoseReach.LimbVisitor limbs = (transform, limbPath, strength) -> operate(operation, transform, mask, evaluation, strength);

        reach.forEachTransform(limbs);
        reach.forEachBone(limbs);
    }

    /**
     * One target: Math scales the value (an amplitude, as the Shake scales its sample), Replace scales the weight of each component
     * (the mix between the base and the value).
     */
    static void operate(Operation operation, Transform transform, ToDoubleFunction<String> mask, Values evaluation, float strength)
    {
        if (operation == Operation.ADD)
        {
            FormulaMath.add(transform, mask, (axis, base) -> evaluation.value(axis, base) * strength);
        }
        else
        {
            FormulaMath.replace(transform, (id) -> mask.applyAsDouble(id) * strength, evaluation::value);
        }
    }

    private static List<String> defaults(AxisModifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type == null ? ModifierTransformComponent.SHAKE_DEFAULT_IDS : type.getDefaultComponentMask();
    }
}

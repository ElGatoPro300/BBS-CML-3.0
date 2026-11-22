package mchorse.bbs_mod.modifiers.formula;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;
import java.util.Set;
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

    public static void apply(FormulaModifier modifier, Operation operation, PoseTarget target, ModifierEnv env)
    {
        Pose pose = target.pose();
        Transform formTransform = target.formTransform();
        Transform bodyPartTransform = target.partTransform();
        String prefix = target.prefix();
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();

        /* The replay pose bindings go first and are independent of the Form and Limb scopes, as the Shake's */
        FormulaBindingApplier.applyPose(modifier, operation, pose, target.positionPath(), env);

        /* Without keyed weights, no target below this host means nothing to apply */
        if (!prefix.isEmpty() && maps == null && !anyTargetUnder(modifier.targetFilter.targets.get(), prefix))
        {
            return;
        }

        String instanceId = modifier.instanceId.get();

        if (modifier.isMuted() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, modifier.enabled.get()))
        {
            return;
        }

        float envelope = Math.min(1F, ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "envelope", tick, modifier.envelope.get()));

        if (envelope <= 0F)
        {
            return;
        }

        ModifierKeyframeBank bank = maps == null ? ModifierKeyframeBank.COMPACT : maps.getActiveBank(instanceId);
        boolean ownerLevel = prefix.isEmpty();
        float epsilon = ModifierScopeWeights.applyEpsilon();
        float formStrength = ownerLevel ? ModifierScopeWeights.resolveForm(context, maps, instanceId, bank, tick, modifier.targetFilter) * envelope : 0F;
        float limbStrength = ModifierScopeWeights.resolveLimb(context, maps, instanceId, bank, tick, modifier.targetFilter) * envelope;

        if (formStrength <= epsilon && limbStrength <= epsilon)
        {
            return;
        }

        /* Once per target: the variables of the tick and the instance, and the formula (or the two around the tick) */
        FormulaEvaluation evaluation = modifier.evaluation(env);
        ToDoubleFunction<String> mask = ModifierComponentMaskWeights.resolver(
            context, maps, instanceId, tick, modifier.componentMask, defaults(modifier)
        );

        /* The Form scope belongs to the owner form only */
        if (ownerLevel && formStrength > epsilon && formTransform != null)
        {
            operate(operation, formTransform, mask, evaluation, formStrength);
        }

        if (limbStrength <= epsilon)
        {
            return;
        }

        Set<String> targets = modifier.targetFilter.targets.get();

        /* The owner's base transform is the "self" pseudo-bone */
        if (ownerLevel && formTransform != null)
        {
            limb(operation, formTransform, LimbTarget.SELF_SEGMENT, mask, evaluation, limbStrength, context, maps, instanceId, tick, targets, epsilon);
        }

        if (pose != null)
        {
            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                limb(operation, entry.getValue(), prefix + LimbTarget.boneId(entry.getKey()), mask, evaluation, limbStrength, context, maps, instanceId, tick, targets, epsilon);
            }
        }

        if (bodyPartTransform != null && target.part() != null)
        {
            limb(operation, bodyPartTransform, prefix + LimbTarget.bodyPartSelfId(target.part().getUid()), mask, evaluation, limbStrength, context, maps, instanceId, tick, targets, epsilon);
        }
    }

    private static void limb(
        Operation operation,
        Transform transform,
        String limbPath,
        ToDoubleFunction<String> mask,
        FormulaEvaluation evaluation,
        float limbStrength,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        Set<String> targets,
        float epsilon
    )
    {
        float strength = limbStrength * ModifierTargetWeights.resolve(context, maps, instanceId, limbPath, tick, targets);

        if (strength > epsilon)
        {
            operate(operation, transform, mask, evaluation, strength);
        }
    }

    /**
     * One target: Math scales the value (an amplitude, as the Shake scales its sample), Replace scales the weight of each component
     * (the mix between the base and the value).
     */
    static void operate(Operation operation, Transform transform, ToDoubleFunction<String> mask, FormulaEvaluation evaluation, float strength)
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

    private static List<String> defaults(FormulaModifier modifier)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        return type == null ? ModifierTransformComponent.SHAKE_DEFAULT_IDS : type.getDefaultComponentMask();
    }

    private static boolean anyTargetUnder(Set<String> targets, String prefix)
    {
        for (String target : targets)
        {
            if (target.startsWith(prefix))
            {
                return true;
            }
        }

        return false;
    }
}

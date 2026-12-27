package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierAmountScopeMti;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPhaseExtras;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayShakeSample;
import mchorse.bbs_mod.modifiers.runtime.ModifierTransformShakeApply;
import mchorse.bbs_mod.modifiers.runtime.PoseReach;
import mchorse.bbs_mod.utils.pose.Transform;

import org.joml.Vector3f;

import java.util.List;
import java.util.function.ToDoubleBiFunction;
import java.util.function.ToDoubleFunction;

/**
 * What the Shake does at each target of the pose walk (a form transform, a
 * body-part transform, the bones of a pose). The walk itself only asks the
 * modifier to apply; everything Shake-specific lives here.
 */
public final class ShakePoseApplier
{
    /** The amount goes with the weight of each scope, so a fade between scopes has no bump in the middle ({@link ModifierAmountScopeMti}). */
    private static final PoseReach.Weights AMOUNT = new PoseReach.Weights()
    {
        @Override
        public float form(Modifier modifier, ModifierEnv env)
        {
            ShakeModifier shake = (ShakeModifier) modifier;
            float strength = ModifierAmountScopeMti.formStrength(
                env.keyContext(), env.maps(), shake.instanceId.get(), env.tick(), shake.amount.get(), shake.targetFilter
            );

            return ruled(shake, env, strength, PoseReach.SCOPES::form);
        }

        @Override
        public float limb(Modifier modifier, ModifierEnv env)
        {
            ShakeModifier shake = (ShakeModifier) modifier;
            float strength = ModifierAmountScopeMti.limbStrength(
                env.keyContext(), env.maps(), shake.instanceId.get(), env.tick(), shake.amount.get(), shake.targetFilter
            );

            return ruled(shake, env, strength, PoseReach.SCOPES::limb);
        }
    };

    private ShakePoseApplier()
    {
    }

    /**
     * The Shake's part of the pose walk: the replay pose bindings, then the
     * form / limb / body-part contribution, for one target.
     */
    public static void apply(ShakeModifier shake, PoseTarget target, ModifierEnv env)
    {
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();

        /* Independent scope weights: Replay overlay and Form/Limb MTI may
         * both apply when their weights are non-zero (crossfade). */
        if (target.pose() != null)
        {
            ModifierReplayShakeSample replaySample = ModifierReplayShakeSample.resolve(shake, env);

            if (replaySample != null)
            {
                ModifierReplayOverlay.applyPoseBindings(
                    target.pose(), shake, replaySample, context, maps, tick, target.positionPath()
                );
            }
        }

        PoseReach reach = PoseReach.of(shake, target, env, AMOUNT);

        if (reach == null)
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ToDoubleFunction<String> maskWeights = ModifierComponentMaskWeights.resolver(
            context, maps, instanceId, tick, shake.componentMask, defaultsFor(shake)
        );
        float speed = ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "speed", tick, shake.speed.get());
        float phase = ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "phase", tick, shake.phase.get());
        /* The angle of every limb, but for the phase each one adds */
        float angle = tick * speed + phase;
        Vector3f wave = wave(angle);

        if (reach.form() > 0F)
        {
            shake(target.formTransform(), maskWeights, wave, reach.form());
        }

        PoseReach.LimbVisitor limbs = (transform, limbPath, strength) ->
        {
            float extra = ModifierPhaseExtras.resolveLimb(context, maps, instanceId, limbPath, tick);

            shake(transform, maskWeights, extra == 0F ? wave : wave(angle + extra), strength);
        };

        reach.forEachTransform(limbs);
        reach.forEachBone(limbs);
    }

    private static void shake(Transform transform, ToDoubleFunction<String> maskWeights, Vector3f wave, float strength)
    {
        ModifierTransformShakeApply.apply(transform, maskWeights, wave.x * strength, wave.y * strength, wave.z * strength);
    }

    /** The movement at an angle, for an amount of 1. */
    private static Vector3f wave(float angle)
    {
        return new Vector3f((float) Math.sin(angle), (float) (Math.cos(angle) * 0.5F), (float) (Math.sin(angle * 0.5F) * 0.5F));
    }

    private static List<String> defaultsFor(ShakeModifier shake)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(shake.getType());

        return type == null ? ModifierTransformComponent.SHAKE_DEFAULT_IDS : type.getDefaultComponentMask();
    }

    /** A rule on the amount: the strength already has the keyed amount in it, so it is scaled from that one to the one of the rule. */
    private static float ruled(ShakeModifier shake, ModifierEnv env, float strength, ToDoubleBiFunction<Modifier, ModifierEnv> scope)
    {
        String instanceId = shake.instanceId.get();
        ModifierOverrides overrides = env.overrides();

        if (overrides == null || !overrides.has(instanceId, "amount"))
        {
            return strength;
        }

        float raw = ModifierKeyframeResolver.resolveFloat(
            env.keyContext(), env.maps(), ModifierKeyframePaths.path(instanceId, "amount"), env.tick(), shake.amount.get()
        );
        float effective = (float) overrides.apply(instanceId, "amount", ValueType.FLOAT, raw);

        return Math.abs(raw) > 1.0E-6F ? strength * (effective / raw) : effective * (float) scope.applyAsDouble(shake, env);
    }
}

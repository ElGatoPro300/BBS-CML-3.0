package mchorse.bbs_mod.modifiers.types.shake;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;
import mchorse.bbs_mod.modifiers.keyframes.ModifierAmountScopeMti;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierPhaseExtras;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayOverlay;
import mchorse.bbs_mod.modifiers.runtime.ModifierReplayShakeSample;
import mchorse.bbs_mod.modifiers.runtime.ModifierTransformShakeApply;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * What the Shake does at each target of the pose walk (a form transform, a
 * body-part transform, the bones of a pose). The walk itself only asks the
 * modifier to apply; everything Shake-specific lives here.
 */
public final class ShakePoseApplier
{
    private ShakePoseApplier()
    {
    }

    /**
     * The Shake's part of the pose walk: the replay pose bindings, then the
     * form / limb / body-part contribution, for one target.
     */
    public static void apply(ShakeModifier shake, PoseTarget target, ModifierEnv env)
    {
        Pose pose = target.pose();
        Transform formTransform = target.formTransform();
        Transform bodyPartTransform = target.partTransform();
        BodyPart bodyPart = target.part();
        String prefix = target.prefix();
        String positionPath = target.positionPath();
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();

        /* Independent scope weights: Replay overlay and Form/Limb MTI may
         * both apply when their weights are non-zero (crossfade). */
        if (pose != null)
        {
            ModifierReplayShakeSample replaySample = ModifierReplayShakeSample.resolve(
                shake, context, maps, tick
            );

            if (replaySample != null)
            {
                ModifierReplayOverlay.applyPoseBindings(
                    pose, shake, replaySample, context, maps, tick, positionPath
                );
            }
        }

        /* Without keyed weights, no target below this host means nothing to apply. */
        if (!prefix.isEmpty() && maps == null && !anyTargetUnder(shake.targetFilter.targets.get(), prefix))
        {
            return;
        }

        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        boolean enabled = !shake.muted.get() && ModifierParamResolver.resolveBooleanHost(
            context, maps, instanceId, "enabled", tick, shake.enabled.get()
        );

        if (!enabled)
        {
            return;
        }

        ShakeContribution contribution = resolveShakeContribution(
            shake, context, maps, tick
        );

        if (contribution == null)
        {
            return;
        }

        dispatchShake(
            formTransform, pose, bodyPartTransform, bodyPart, shake, contribution, prefix, context, maps, tick
        );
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

    private static void dispatchShake(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        ShakeModifier shake,
        ShakeContribution contribution,
        String prefix,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        String instanceId = shake.instanceId.get();
        List<String> defaults = defaultsFor(shake);
        ToDoubleFunction<String> maskWeights = ModifierComponentMaskWeights.resolver(
            context, maps, instanceId, tick, shake.componentMask, defaults
        );
        float epsilon = ModifierScopeWeights.applyEpsilon();
        ShakeSample sharedSample = contribution.sample;
        float formStrength = contribution.formStrength;
        float limbStrength = contribution.limbStrength;
        boolean ownerLevel = prefix.isEmpty();

        /* Form scope belongs to the owner form only. */
        if (ownerLevel && formStrength > epsilon && formTransform != null)
        {
            ModifierTransformShakeApply.apply(
                formTransform,
                maskWeights,
                sharedSample.dx * formStrength,
                sharedSample.dy * formStrength,
                sharedSample.dz * formStrength
            );
        }

        if (limbStrength <= epsilon)
        {
            return;
        }

        LimbPass pass = new LimbPass(shake, contribution, maskWeights, context, maps, tick, epsilon);

        /* The owner's base transform is the "self" pseudo-bone. */
        if (ownerLevel && formTransform != null)
        {
            pass.apply(formTransform, LimbTarget.SELF_SEGMENT);
        }

        if (pose != null)
        {
            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                pass.apply(entry.getValue(), prefix + LimbTarget.boneId(entry.getKey()));
            }
        }

        if (bodyPartTransform != null && bodyPart != null)
        {
            pass.apply(bodyPartTransform, prefix + LimbTarget.bodyPartSelfId(bodyPart.getUid()));
        }
    }

    /**
     * Re-sample when this limb's phase extra ≠ 0; otherwise reuse the shared unit sample.
     */
    private static ShakeSample sampleForLimb(
        ShakeContribution contribution,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String limbPath,
        float tick,
        ShakeSample sharedSample
    )
    {
        float phaseExtra = ModifierPhaseExtras.resolveLimb(
            context, maps, instanceId, limbPath, tick
        );

        if (phaseExtra == 0F)
        {
            return sharedSample;
        }

        return sampleAngle(contribution.angleBase + phaseExtra);
    }

    private static List<String> defaultsFor(ShakeModifier shake)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(shake.getType());

        return type == null ? ModifierTransformComponent.SHAKE_DEFAULT_IDS : type.getDefaultComponentMask();
    }

    /**
     * Unit procedural sample (amount=1) plus MTI {@code amount×scope} strengths
     * scaled by envelope. Skips when both strengths are ~0.
     */
    private static ShakeContribution resolveShakeContribution(
        ShakeModifier shake,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        float envelope = ModifierParamResolver.resolveFloatHost(
            context, maps, instanceId, "envelope", tick, shake.envelope.get()
        );

        if (envelope <= 0F)
        {
            return null;
        }

        if (envelope > 1F)
        {
            envelope = 1F;
        }

        float amountFallback = shake.amount.get();
        float formStrength = ModifierAmountScopeMti.formStrength(
            context, maps, instanceId, tick, amountFallback, shake.targetFilter
        ) * envelope;
        float limbStrength = ModifierAmountScopeMti.limbStrength(
            context, maps, instanceId, tick, amountFallback, shake.targetFilter
        ) * envelope;

        /* Rules on the amount: the keyed strengths already embed amount x scope, so rescale them. */
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        if (overrides != null && overrides.has(instanceId, "amount"))
        {
            float raw = ModifierKeyframeResolver.resolveFloat(
                context, maps, ModifierKeyframePaths.path(instanceId, bank, "amount"), tick, amountFallback
            );
            float effective = (float) overrides.apply(instanceId, "amount", ValueType.FLOAT, raw);

            if (Math.abs(raw) > 1.0E-6F)
            {
                formStrength *= effective / raw;
                limbStrength *= effective / raw;
            }
            else
            {
                formStrength = effective * ModifierScopeWeights.resolveForm(
                    context, maps, instanceId, bank, tick, shake.targetFilter
                ) * envelope;
                limbStrength = effective * ModifierScopeWeights.resolveLimb(
                    context, maps, instanceId, bank, tick, shake.targetFilter
                ) * envelope;
            }
        }
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (formStrength <= epsilon && limbStrength <= epsilon)
        {
            return null;
        }

        float speed = ModifierParamResolver.resolveFloatHost(
            context, maps, instanceId, "speed", tick, shake.speed.get()
        );
        float phaseGeneral = ModifierParamResolver.resolveFloatHost(
            context, maps, instanceId, "phase", tick, shake.phase.get()
        );

        /*
         * Angle base = tick×speed + general phase.
         * Per-limb extras are applied in {@link #dispatchShake} (re-sample when ≠ 0).
         */
        float angleBase = tick * speed + phaseGeneral;

        return new ShakeContribution(sampleAngle(angleBase), formStrength, limbStrength, angleBase);
    }

    private static ShakeSample sampleAngle(float angle)
    {
        float dx = (float) Math.sin(angle);
        float dy = (float) (Math.cos(angle) * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * 0.5F);

        return new ShakeSample(dx, dy, dz);
    }

    /**
     * One Shake instance applied to several Limb targets of a host: weight,
     * optional per-target phase extra, then the sequential compose.
     */
    private static final class LimbPass
    {
        private final String instanceId;
        private final Set<String> formTargets;
        private final ShakeContribution contribution;
        private final ToDoubleFunction<String> maskWeights;
        private final ModifierKeyframeContext context;
        private final ModifierKeyframeMaps maps;
        private final float tick;
        private final float epsilon;

        private LimbPass(
            ShakeModifier shake,
            ShakeContribution contribution,
            ToDoubleFunction<String> maskWeights,
            ModifierKeyframeContext context,
            ModifierKeyframeMaps maps,
            float tick,
            float epsilon
        )
        {
            this.instanceId = shake.instanceId.get();
            this.formTargets = shake.targetFilter.targets.get();
            this.contribution = contribution;
            this.maskWeights = maskWeights;
            this.context = context;
            this.maps = maps;
            this.tick = tick;
            this.epsilon = epsilon;
        }

        private void apply(Transform target, String limbPath)
        {
            float weight = ModifierTargetWeights.resolve(
                this.context, this.maps, this.instanceId, limbPath, this.tick, this.formTargets
            );
            float scale = this.contribution.limbStrength * weight;

            if (scale <= this.epsilon)
            {
                return;
            }

            ShakeSample sample = sampleForLimb(
                this.contribution, this.context, this.maps, this.instanceId, limbPath, this.tick, this.contribution.sample
            );

            ModifierTransformShakeApply.apply(
                target,
                this.maskWeights,
                sample.dx * scale,
                sample.dy * scale,
                sample.dz * scale
            );
        }
    }

    private static final class ShakeContribution
    {
        private final ShakeSample sample;
        private final float formStrength;
        private final float limbStrength;
        /** {@code tick×speed + phaseGeneral} (no limb extra). */
        private final float angleBase;

        private ShakeContribution(
            ShakeSample sample,
            float formStrength,
            float limbStrength,
            float angleBase
        )
        {
            this.sample = sample;
            this.formStrength = formStrength;
            this.limbStrength = limbStrength;
            this.angleBase = angleBase;
        }
    }

    private static final class ShakeSample
    {
        private final float dx;
        private final float dy;
        private final float dz;

        private ShakeSample(float dx, float dy, float dz)
        {
            this.dx = dx;
            this.dy = dy;
            this.dz = dz;
        }
    }
}

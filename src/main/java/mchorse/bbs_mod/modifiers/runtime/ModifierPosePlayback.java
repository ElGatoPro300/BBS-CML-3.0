package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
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
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierLimbPaths;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Applies ephemeral Shake offsets onto form-root / limb / body-part transform
 * copies (never mutates persisted form data).
 *
 * <p>Evaluate order (4i): {@code form.modifiers} then optional context stack,
 * each bottom→top. Composition within a target uses sequential local-frame
 * compose (4l). StructuralWalk (4l-d): one ordered pass dispatches by
 * {@link ModifierScope} to whichever targets are non-null — Form and Limb stay
 * independent matrices; this unifies the walk for future Array/RENDER types.
 *
 * <p>Shake procedural phase uses the concat stack index (form then context),
 * so timeline drag and form-editor reorder both change the sampled waveform
 * mix (including translate-only stacks). Keyframes stay keyed by
 * {@code instanceId}.
 *
 * <p>Addon authors should implement {@link IModifierType} (scope + evaluate);
 * renderers keep calling the {@code applyTo*} facades. A future single-site
 * pre-pass can call {@link #applyOrdered} with form + pose together.
 */
public final class ModifierPosePlayback
{
    private ModifierPosePlayback()
    {
    }

    /**
     * Limb-scoped Shake onto {@code pose}. Form-scoped instances are ignored
     * here (see {@link #applyToFormTransform}).
     */
    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToPose(pose, form, context, maps, tick, null);
    }

    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        if (pose == null || pose.transforms.isEmpty())
        {
            return;
        }

        applyOrdered(null, pose, null, null, form, context, maps, tick, contextModifiers);
    }

    /**
     * Limb-scoped Shake onto a <em>copy</em> of a body-part transform when that
     * part is selected under LIMB targets. Form-scoped instances are ignored.
     */
    public static void applyToBodyPartTransform(
        Transform transform,
        Form ownerForm,
        BodyPart part,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToBodyPartTransform(transform, ownerForm, part, context, maps, tick, null);
    }

    public static void applyToBodyPartTransform(
        Transform transform,
        Form ownerForm,
        BodyPart part,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyOrdered(null, null, transform, part, ownerForm, context, maps, tick, contextModifiers);
    }

    /**
     * Form-scoped Shake onto a <em>copy</em> of the form root transform.
     * Limb-scoped instances are ignored here.
     */
    public static void applyToFormTransform(
        Transform transform,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyToFormTransform(transform, form, context, maps, tick, null);
    }

    public static void applyToFormTransform(
        Transform transform,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        applyOrdered(transform, null, null, null, form, context, maps, tick, contextModifiers);
    }

    /**
     * StructuralWalk entry: form-then-context, dispatch by scope to non-null
     * targets. Facades pass a single target; a future Array/RENDER pre-pass may
     * supply form + pose in one call.
     */
    public static void applyOrdered(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack contextModifiers
    )
    {
        if (!ModifiersFeatures.isEnabled() || form == null || context == null)
        {
            return;
        }

        if (formTransform == null && pose == null && (bodyPartTransform == null || bodyPart == null))
        {
            return;
        }

        if (!hasModifiers(form.modifiers) && !hasModifiers(contextModifiers))
        {
            return;
        }

        /* Concat visual index (form then context); drives Shake phase. */
        int[] stackIndex = new int[] {0};

        walkStack(formTransform, pose, bodyPartTransform, bodyPart, form.modifiers, null, context, maps, tick, stackIndex);
        walkStack(formTransform, pose, bodyPartTransform, bodyPart, contextModifiers, form.modifiers, context, maps, tick, stackIndex);
    }

    private static void walkStack(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        ModifierStack stack,
        ModifierStack skipIfAlsoIn,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        int[] stackIndex
    )
    {
        if (!hasModifiers(stack))
        {
            return;
        }

        for (Modifier modifier : stack.getAllTyped())
        {
            if (skipIfAlsoIn != null && skipIfAlsoIn.findByInstanceId(modifier.instanceId.get()) != null)
            {
                continue;
            }

            /* Every visible stack slot consumes an index (matches timeline / form list). */
            int index = stackIndex[0]++;

            if (!(modifier instanceof ShakeModifier shake))
            {
                continue;
            }

            if (shake.targetFilter.getScope() == ModifierScope.REPLAY)
            {
                ModifierReplayShakeSample replaySample = ModifierReplayShakeSample.resolve(
                    shake, context, maps, tick, index
                );

                if (replaySample != null && pose != null)
                {
                    ModifierReplayOverlay.applyPoseBindings(
                        pose, shake, replaySample, context, maps, tick
                    );
                }

                continue;
            }

            String instanceId = shake.instanceId.get();
            ModifierKeyframeBank bank = maps == null
                ? ModifierKeyframeBank.COMPACT
                : maps.getActiveBank(instanceId);
            boolean enabled = ModifierKeyframeResolver.resolveBoolean(
                context,
                maps,
                ModifierKeyframePaths.path(instanceId, bank, "enabled"),
                tick,
                shake.enabled.get()
            );

            if (!enabled)
            {
                continue;
            }

            ShakeContribution contribution = resolveShakeContribution(
                shake, context, maps, tick, index
            );

            if (contribution == null)
            {
                continue;
            }

            dispatchShake(
                formTransform, pose, bodyPartTransform, bodyPart, shake, contribution, context, maps, tick
            );
        }
    }

    private static void dispatchShake(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        ShakeModifier shake,
        ShakeContribution contribution,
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

        if (formStrength > epsilon && formTransform != null)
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

        Set<String> formTargets = shake.targetFilter.targets.get();

        if (pose != null)
        {
            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                String limbPath = ModifierLimbPaths.limb(entry.getKey());
                float boneW = ModifierTargetWeights.resolve(
                    context, maps, instanceId, limbPath, tick, formTargets
                );
                float scale = limbStrength * boneW;

                if (scale <= epsilon)
                {
                    continue;
                }

                ShakeSample sample = sampleForLimb(
                    contribution, context, maps, instanceId, limbPath, tick, sharedSample
                );

                ModifierTransformShakeApply.apply(
                    entry.getValue(),
                    maskWeights,
                    sample.dx * scale,
                    sample.dy * scale,
                    sample.dz * scale
                );
            }
        }

        if (bodyPartTransform != null && bodyPart != null)
        {
            String bone = bodyPart.bone.get();
            String limbPath = bone.isEmpty()
                ? ""
                : ModifierLimbPaths.bodyPart(bone, bodyPart.getId());
            float boneW = ModifierTargetWeights.resolve(
                context, maps, instanceId, limbPath, tick, formTargets
            );
            float scale = limbStrength * boneW;

            if (scale > epsilon)
            {
                ShakeSample sample = sampleForLimb(
                    contribution, context, maps, instanceId, limbPath, tick, sharedSample
                );

                ModifierTransformShakeApply.apply(
                    bodyPartTransform,
                    maskWeights,
                    sample.dx * scale,
                    sample.dy * scale,
                    sample.dz * scale
                );
            }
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

    private static boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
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
        float tick,
        int stackIndex
    )
    {
        String instanceId = shake.instanceId.get();
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        float envelope = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "envelope"),
            tick,
            shake.envelope.get()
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
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (formStrength <= epsilon && limbStrength <= epsilon)
        {
            return null;
        }

        float speed = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "speed"),
            tick,
            shake.speed.get()
        );
        float phaseGeneral = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.phasePath(instanceId, bank),
            tick,
            shake.phase.get()
        );

        /*
         * Angle base = tick×speed + stackIndex golden phase + general phase.
         * Per-limb extras are applied in {@link #dispatchShake} (re-sample when ≠ 0).
         */
        float angleBase = tick * speed + phaseForStackIndex(stackIndex) + phaseGeneral;

        return new ShakeContribution(sampleAngle(angleBase), formStrength, limbStrength, angleBase);
    }

    /** Stable per-slot phase in radians (golden-angle steps). */
    private static float phaseForStackIndex(int stackIndex)
    {
        if (stackIndex < 0)
        {
            stackIndex = 0;
        }

        return stackIndex * 2.3999632F;
    }

    private static ShakeSample sampleAngle(float angle)
    {
        float dx = (float) Math.sin(angle);
        float dy = (float) (Math.cos(angle) * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * 0.5F);

        return new ShakeSample(dx, dy, dz);
    }

    private static final class ShakeContribution
    {
        private final ShakeSample sample;
        private final float formStrength;
        private final float limbStrength;
        /** {@code tick×speed + stackPhase + phaseGeneral} (no limb extra). */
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

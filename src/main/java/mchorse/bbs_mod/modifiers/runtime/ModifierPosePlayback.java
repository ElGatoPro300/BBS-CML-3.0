package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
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
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.modifiers.types.variables.ModifierRuleHost;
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
 * <p>Evaluate order (4i): ancestors' {@code form.modifiers} (outermost first),
 * the form's own {@code form.modifiers}, then the optional context stack, each
 * bottom→top. Composition within a target uses sequential local-frame
 * compose (4l). StructuralWalk (4l-d): one ordered pass dispatches by
 * {@link ModifierScope} to whichever targets are non-null — Form and Limb stay
 * independent matrices; this unifies the walk for future Array/RENDER types.
 *
 * <p>Shake angle is {@code tick×speed + phase}; stack order does not offset the
 * wave, so identical Shakes add up. Reordering matters where composition is
 * non-commutative (rotation, scale, translate after rotation); translate-only
 * Shakes commute. Keyframes stay keyed by {@code instanceId}.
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
     * StructuralWalk entry: the stacks of the host's ancestors (outermost first),
     * the host's own stack, then the context stack; dispatch by scope to non-null
     * targets. Facades pass a single target; a future Array/RENDER pre-pass may
     * supply form + pose in one call.
     *
     * <p>Only the owner form receives Form scope and its own {@code self}. An
     * ancestor's modifiers (and the context stack, owned by the root form) reach
     * a nested host through Limb targets prefixed with the body-part chain
     * ({@link LimbTarget}, e.g. {@code bp/3/limb/head}).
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

        if (!hasModifiers(form.modifiers) && !hasModifiers(contextModifiers)
            && !ModifierHostChain.anyAncestorHasModifiers(form))
        {
            return;
        }

        ModifierHostChain chain = form.modifierPlayback.hostChain(form);
        Map<Modifier, Float> ticks = form.modifierPlayback.getModifierTicks();

        /* The context stack is owned by the root form of the tree; its anchored
         * modifiers interleave with the root stack, the rest run last. */
        Form owner = chain.depth() == 0 ? form : chain.ancestor(0);
        ModifierRuleHost.prepare(
            maps, context, tick, ModifierEvaluationOrder.merge(owner.modifiers, contextModifiers), form.modifierPlayback.getInstance()
        );

        ModifierEvaluationOrder.Split split = ModifierEvaluationOrder.split(
            owner.modifiers.getAllTyped(), contextModifiers == null ? null : contextModifiers.getAllTyped()
        );

        for (int i = 0; i < chain.depth(); i++)
        {
            walkStack(
                formTransform, pose, bodyPartTransform, bodyPart,
                i == 0 ? split.head() : chain.ancestor(i).modifiers.getAllTyped(),
                chain.prefixFrom(i), chain.uidPathFrom(i), context, maps, tick, ticks
            );
        }

        if (chain.depth() > 0)
        {
            walkStack(
                formTransform, pose, bodyPartTransform, bodyPart,
                form.modifiers.getAllTyped(), "", "", context, maps, tick, ticks
            );
        }
        else
        {
            walkStack(
                formTransform, pose, bodyPartTransform, bodyPart,
                split.head(), "", "", context, maps, tick, ticks
            );
        }

        walkStack(
            formTransform, pose, bodyPartTransform, bodyPart,
            split.tail(), chain.prefixFrom(0), chain.uidPathFrom(0), context, maps, tick, ticks
        );
    }

    /**
     * @param prefix        body-part chain from the stack owner to the host ({@code ""} for the owner)
     * @param positionPath   stable property-path prefix from the stack owner to the host (for pose-binding paths)
     */
    private static void walkStack(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        List<Modifier> stack,
        String prefix,
        String positionPath,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float baseTick,
        Map<Modifier, Float> ticks
    )
    {
        for (Modifier modifier : stack)
        {
            if (!(modifier instanceof ShakeModifier shake))
            {
                continue;
            }

            float tick = ticks == null ? baseTick : ticks.getOrDefault(modifier, baseTick);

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
                continue;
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
                continue;
            }

            ShakeContribution contribution = resolveShakeContribution(
                shake, context, maps, tick
            );

            if (contribution == null)
            {
                continue;
            }

            dispatchShake(
                formTransform, pose, bodyPartTransform, bodyPart, shake, contribution, prefix, context, maps, tick
            );
        }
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

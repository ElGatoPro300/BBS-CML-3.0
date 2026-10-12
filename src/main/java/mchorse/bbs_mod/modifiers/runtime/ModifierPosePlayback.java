package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierComponentMaskWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeBank;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierLimbPaths;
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

            ShakeSample sample = sampleShake(shake, context, maps, tick, index);

            if (sample == null)
            {
                continue;
            }

            dispatchShake(formTransform, pose, bodyPartTransform, bodyPart, shake, sample, context, maps, tick);
        }
    }

    private static void dispatchShake(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        ShakeModifier shake,
        ShakeSample sample,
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
        float wForm = ModifierScopeWeights.resolveForm(context, maps, instanceId, tick, shake.targetFilter);
        float wLimb = ModifierScopeWeights.resolveLimb(context, maps, instanceId, tick, shake.targetFilter);
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (wForm > epsilon && formTransform != null)
        {
            ModifierTransformShakeApply.apply(
                formTransform,
                maskWeights,
                sample.dx * wForm,
                sample.dy * wForm,
                sample.dz * wForm
            );
        }

        if (wLimb <= epsilon)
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
                float scale = wLimb * boneW;

                if (scale <= epsilon)
                {
                    continue;
                }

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
            float scale = wLimb * boneW;

            if (scale > epsilon)
            {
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

    private static boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
    }

    private static List<String> defaultsFor(ShakeModifier shake)
    {
        IModifierType type = ModifierRegistry.INSTANCE.get(shake.getType());

        return type == null ? ModifierTransformComponent.SHAKE_DEFAULT_IDS : type.getDefaultComponentMask();
    }

    private static ShakeSample sampleShake(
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

        float amount = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "amount"),
            tick,
            shake.amount.get()
        );
        float speed = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            ModifierKeyframePaths.path(instanceId, bank, "speed"),
            tick,
            shake.speed.get()
        );

        amount *= envelope;

        if (amount == 0F)
        {
            return null;
        }

        /*
         * Phase follows concat stack index (form list / timeline order), not
         * instanceId — reordering slots changes the procedural mix (including
         * translate-only pairs) the same way swapping amount/speed between
         * tracks does. Compose math for pure T⊕T still commutes; this is
         * order-dependent sampling.
         */
        float phase = phaseForStackIndex(stackIndex);
        float angle = tick * speed + phase;
        float dx = (float) (Math.sin(angle) * amount);
        float dy = (float) (Math.cos(angle) * amount * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * amount * 0.5F);

        return new ShakeSample(dx, dy, dz);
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

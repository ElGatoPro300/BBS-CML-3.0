package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierStack;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Map;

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

        walkStack(formTransform, pose, bodyPartTransform, bodyPart, form.modifiers, null, context, maps, tick);
        walkStack(formTransform, pose, bodyPartTransform, bodyPart, contextModifiers, form.modifiers, context, maps, tick);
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
        float tick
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

            if (!(modifier instanceof ShakeModifier shake) || !shake.enabled.get())
            {
                continue;
            }

            ShakeSample sample = sampleShake(shake, context, maps, tick);

            if (sample == null)
            {
                continue;
            }

            dispatchShake(formTransform, pose, bodyPartTransform, bodyPart, shake, sample);
        }
    }

    private static void dispatchShake(
        Transform formTransform,
        Pose pose,
        Transform bodyPartTransform,
        BodyPart bodyPart,
        ShakeModifier shake,
        ShakeSample sample
    )
    {
        ModifierScope scope = shake.targetFilter.getScope();
        List<String> defaults = defaultsFor(shake);

        if (scope == ModifierScope.FORM)
        {
            if (formTransform != null)
            {
                ModifierTransformShakeApply.apply(
                    formTransform,
                    shake.componentMask,
                    defaults,
                    sample.dx,
                    sample.dy,
                    sample.dz
                );
            }

            return;
        }

        if (scope != ModifierScope.LIMB)
        {
            return;
        }

        ModifierTargetFilter filter = shake.targetFilter;

        if (pose != null)
        {
            for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
            {
                if (!filter.matches(ModifierScope.LIMB, entry.getKey()))
                {
                    continue;
                }

                ModifierTransformShakeApply.apply(
                    entry.getValue(),
                    shake.componentMask,
                    defaults,
                    sample.dx,
                    sample.dy,
                    sample.dz
                );
            }
        }

        if (bodyPartTransform != null && bodyPart != null && filter.matchesBodyPart(bodyPart))
        {
            ModifierTransformShakeApply.apply(
                bodyPartTransform,
                shake.componentMask,
                defaults,
                sample.dx,
                sample.dy,
                sample.dz
            );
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
        float tick
    )
    {
        float envelope = shake.envelope.get();

        if (envelope <= 0F)
        {
            return null;
        }

        if (envelope > 1F)
        {
            envelope = 1F;
        }

        String instanceId = shake.instanceId.get();
        String amountPath = ModifierKeyframePaths.path(instanceId, "amount");
        String speedPath = ModifierKeyframePaths.path(instanceId, "speed");

        float amount = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            amountPath,
            tick,
            shake.amount.get()
        );
        float speed = ModifierKeyframeResolver.resolveFloat(
            context,
            maps,
            speedPath,
            tick,
            shake.speed.get()
        );

        amount *= envelope;

        if (amount == 0F)
        {
            return null;
        }

        float phase = (instanceId.hashCode() & 0xFFFF) / 65535F * ((float) Math.PI * 2F);
        float angle = tick * speed + phase;
        float dx = (float) (Math.sin(angle) * amount);
        float dy = (float) (Math.cos(angle) * amount * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * amount * 0.5F);

        return new ShakeSample(dx, dy, dz);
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

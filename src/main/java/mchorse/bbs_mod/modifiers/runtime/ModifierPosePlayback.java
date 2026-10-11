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
 * Applies ephemeral Shake offsets. Limb scope writes into a pose copy; Form
 * scope writes into a form-root transform copy (see form renderer).
 *
 * <p>Evaluate order (4i): {@code form.modifiers} then optional context stack
 * (film/state-only), each bottom→top. Within a walk, deltas use sequential
 * local-frame composition (4l) so stack order can matter.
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
        if (!ModifiersFeatures.isEnabled() || pose == null || form == null || context == null)
        {
            return;
        }

        if (pose.transforms.isEmpty())
        {
            return;
        }

        if (!hasModifiers(form.modifiers) && !hasModifiers(contextModifiers))
        {
            return;
        }

        applyLimbStack(pose, form.modifiers, context, maps, tick);
        applyLimbStack(pose, contextModifiers, context, maps, tick, form.modifiers);
    }

    /**
     * Limb-scoped Shake onto a <em>copy</em> of a body-part transform when that
     * part's path is selected. Form-scoped instances are ignored here.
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
        if (!ModifiersFeatures.isEnabled() || transform == null || ownerForm == null || part == null || context == null)
        {
            return;
        }

        if (!hasModifiers(ownerForm.modifiers) && !hasModifiers(contextModifiers))
        {
            return;
        }

        applyBodyPartStack(transform, part, ownerForm.modifiers, context, maps, tick);
        applyBodyPartStack(transform, part, contextModifiers, context, maps, tick, ownerForm.modifiers);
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
        if (!ModifiersFeatures.isEnabled() || transform == null || form == null || context == null)
        {
            return;
        }

        if (!hasModifiers(form.modifiers) && !hasModifiers(contextModifiers))
        {
            return;
        }

        applyFormStack(transform, form.modifiers, context, maps, tick);
        applyFormStack(transform, contextModifiers, context, maps, tick, form.modifiers);
    }

    private static boolean hasModifiers(ModifierStack stack)
    {
        return stack != null && stack.size() > 0;
    }

    private static void applyLimbStack(
        Pose pose,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyLimbStack(pose, stack, context, maps, tick, null);
    }

    private static void applyLimbStack(
        Pose pose,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack skipIfAlsoIn
    )
    {
        if (!hasModifiers(stack))
        {
            return;
        }

        /* Bottom→top; each bone transform uses sequential compose (4l-b). */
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

            if (shake.targetFilter.getScope() != ModifierScope.LIMB)
            {
                continue;
            }

            ShakeSample sample = sampleShake(shake, context, maps, tick);

            if (sample == null)
            {
                continue;
            }

            ModifierTargetFilter filter = shake.targetFilter;
            List<String> defaults = defaultsFor(shake);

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
    }

    private static void applyBodyPartStack(
        Transform transform,
        BodyPart part,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyBodyPartStack(transform, part, stack, context, maps, tick, null);
    }

    private static void applyBodyPartStack(
        Transform transform,
        BodyPart part,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack skipIfAlsoIn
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

            if (shake.targetFilter.getScope() != ModifierScope.LIMB)
            {
                continue;
            }

            if (!shake.targetFilter.matchesBodyPart(part))
            {
                continue;
            }

            ShakeSample sample = sampleShake(shake, context, maps, tick);

            if (sample == null)
            {
                continue;
            }

            ModifierTransformShakeApply.apply(
                transform,
                shake.componentMask,
                defaultsFor(shake),
                sample.dx,
                sample.dy,
                sample.dz
            );
        }
    }

    private static void applyFormStack(
        Transform transform,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        applyFormStack(transform, stack, context, maps, tick, null);
    }

    private static void applyFormStack(
        Transform transform,
        ModifierStack stack,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        ModifierStack skipIfAlsoIn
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

            if (shake.targetFilter.getScope() != ModifierScope.FORM)
            {
                continue;
            }

            ShakeSample sample = sampleShake(shake, context, maps, tick);

            if (sample == null)
            {
                continue;
            }

            ModifierTransformShakeApply.apply(
                transform,
                shake.componentMask,
                defaultsFor(shake),
                sample.dx,
                sample.dy,
                sample.dz
            );
        }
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

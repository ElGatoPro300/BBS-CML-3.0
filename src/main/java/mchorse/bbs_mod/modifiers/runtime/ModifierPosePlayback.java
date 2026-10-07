package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeResolver;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.types.shake.ShakeModifier;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;

import java.util.Map;

/**
 * Applies ephemeral Shake offsets onto a pose. Prefer applying to a
 * <em>render copy</em> (see model renderer), not the persisted form pose.
 */
public final class ModifierPosePlayback
{
    private ModifierPosePlayback()
    {
    }

    /**
     * Apply enabled Shake modifiers for {@code tick} onto {@code pose}.
     * No-op when the feature gate is off or {@code pose} has no transforms
     * (callers should ensure limb entries for FORM scope).
     */
    public static void applyToPose(
        Pose pose,
        Form form,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick
    )
    {
        if (!ModifiersFeatures.isEnabled() || pose == null || form == null || context == null)
        {
            return;
        }

        if (form.modifiers.size() == 0 || pose.transforms.isEmpty())
        {
            return;
        }

        for (Modifier modifier : form.modifiers.getAllTyped())
        {
            if (!(modifier instanceof ShakeModifier shake) || !shake.enabled.get())
            {
                continue;
            }

            float envelope = shake.envelope.get();

            if (envelope <= 0F)
            {
                continue;
            }

            if (envelope > 1F)
            {
                envelope = 1F;
            }

            applyShake(pose, shake, context, maps, tick, envelope);
        }
    }

    private static void applyShake(
        Pose pose,
        ShakeModifier shake,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        float envelope
    )
    {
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
            return;
        }

        float phase = (instanceId.hashCode() & 0xFFFF) / 65535F * ((float) Math.PI * 2F);
        float angle = tick * speed + phase;
        float dx = (float) (Math.sin(angle) * amount);
        float dy = (float) (Math.cos(angle) * amount * 0.5F);
        float dz = (float) (Math.sin(angle * 0.5F) * amount * 0.5F);

        ModifierTargetFilter filter = shake.targetFilter;
        ModifierScope scope = filter.getScope();

        for (Map.Entry<String, PoseTransform> entry : pose.transforms.entrySet())
        {
            String bone = entry.getKey();

            if (!filter.matches(scope, bone))
            {
                continue;
            }

            entry.getValue().translate.add(dx, dy, dz);
        }
    }
}

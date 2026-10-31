package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierTargetWeights;
import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.List;
import java.util.Set;

/**
 * What an Transform Overlay does at each target of the pose walk: the transform of the owner form (Form scope, and the
 * {@code self} target of the Limb scope) and the transform of a body part (its {@code self} target). The bones of a model are
 * not reached: the Pose Overlay is the one that moves them. Everything is added with {@link OverlayMath}.
 */
public final class OverlayTransformApplier
{
    private OverlayTransformApplier()
    {
    }

    public static void apply(OverlayTransformModifier overlay, PoseTarget target, ModifierEnv env)
    {
        Transform formTransform = target.formTransform();
        Transform partTransform = target.isBodyPart() ? target.partTransform() : null;

        if (formTransform == null && partTransform == null)
        {
            return;
        }

        String prefix = target.prefix();
        ModifierKeyframeContext context = env.keyContext();
        ModifierKeyframeMaps maps = env.maps();
        float tick = env.tick();
        Set<String> targets = overlay.targetFilter.targets.get();

        /* Without keys no target below this host means nothing to apply */
        if (!prefix.isEmpty() && maps == null && !anyTargetUnder(targets, prefix))
        {
            return;
        }

        String instanceId = overlay.instanceId.get();

        if (overlay.muted.get() || !ModifierParamResolver.resolveBooleanHost(context, maps, instanceId, "enabled", tick, overlay.enabled.get()))
        {
            return;
        }

        float envelope = Math.min(1F, ModifierParamResolver.resolveFloatHost(context, maps, instanceId, "envelope", tick, overlay.envelope.get()))
            * target.blend();
        float epsilon = ModifierScopeWeights.applyEpsilon();

        if (envelope <= epsilon)
        {
            return;
        }

        /* The Form scope belongs to the owner form only */
        boolean ownerLevel = prefix.isEmpty();
        float formStrength = ownerLevel && formTransform != null
            ? ModifierScopeWeights.resolveForm(context, maps, instanceId, tick, overlay.targetFilter) * envelope
            : 0F;
        float limbStrength = ModifierScopeWeights.resolveLimb(context, maps, instanceId, tick, overlay.targetFilter) * envelope;

        if (formStrength <= epsilon && limbStrength <= epsilon)
        {
            return;
        }

        float[] channels = read(overlay, context, maps, tick);

        if (formStrength > epsilon)
        {
            OverlayMath.add(formTransform, channels, formStrength);
        }

        if (limbStrength <= epsilon)
        {
            return;
        }

        /* The base transform of the owner is the "self" target, the one of a body part is the self of that part */
        if (ownerLevel && formTransform != null)
        {
            addLimb(overlay, formTransform, LimbTarget.SELF_SEGMENT, channels, limbStrength, context, maps, tick, targets);
        }

        if (partTransform != null)
        {
            String limbPath = prefix + LimbTarget.bodyPartSelfId(target.part().getUid());

            addLimb(overlay, partTransform, limbPath, channels, limbStrength, context, maps, tick, targets);
        }
    }

    private static void addLimb(
        OverlayTransformModifier overlay,
        Transform transform,
        String limbPath,
        float[] channels,
        float limbStrength,
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        float tick,
        Set<String> targets
    )
    {
        float weight = ModifierTargetWeights.resolve(context, maps, overlay.instanceId.get(), limbPath, tick, targets) * limbStrength;

        if (weight > ModifierScopeWeights.applyEpsilon())
        {
            OverlayMath.add(transform, channels, weight);
        }
    }

    /** The value of each channel at the tick: the stored one, then its keys, then the rules. */
    private static float[] read(OverlayTransformModifier overlay, ModifierKeyframeContext context, ModifierKeyframeMaps maps, float tick)
    {
        List<String> ids = OverlayTransformChannels.ALL;
        float[] channels = new float[ids.size()];
        String instanceId = overlay.instanceId.get();

        for (int i = 0; i < channels.length; i++)
        {
            String id = ids.get(i);

            channels[i] = ModifierParamResolver.resolveFloatHost(context, maps, instanceId, id, tick, overlay.channel(id).get());
        }

        return channels;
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

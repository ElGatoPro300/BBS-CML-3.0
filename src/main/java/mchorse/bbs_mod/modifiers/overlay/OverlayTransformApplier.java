package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.effects.PoseTarget;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeContext;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.overrides.ModifierParamResolver;
import mchorse.bbs_mod.modifiers.runtime.PoseReach;

import java.util.List;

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
        if (target.formTransform() == null && !target.isBodyPart())
        {
            return;
        }

        PoseReach reach = PoseReach.of(overlay, target, env);

        if (reach == null)
        {
            return;
        }

        float[] channels = read(overlay, env.keyContext(), env.maps(), env.tick());

        if (reach.form() > 0F)
        {
            OverlayMath.add(target.formTransform(), channels, reach.form());
        }

        reach.forEachTransform((transform, limbPath, strength) -> OverlayMath.add(transform, channels, strength));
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
}

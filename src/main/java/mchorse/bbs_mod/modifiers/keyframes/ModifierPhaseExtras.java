package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierReplayBinding;

import java.util.List;
import java.util.Set;

/**
 * Shake {@code phase} case of {@link ModifierPerTargetTracks}: extras under
 * {@code phase/limb/…} and {@code phase/bindings/…}. Empty channels resolve to
 * {@code 0} — never the general {@code phase} default.
 */
public final class ModifierPhaseExtras
{
    private static final String PARAM = "phase";

    private ModifierPhaseExtras()
    {
    }

    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String limbPath,
        float tick
    )
    {
        return ModifierPerTargetTracks.resolveLimb(context, maps, instanceId, PARAM, limbPath, tick);
    }

    public static float resolveBinding(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        float tick
    )
    {
        return ModifierPerTargetTracks.resolveBinding(context, maps, instanceId, PARAM, bindingId, tick);
    }

    public static float resolveBindingBone(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        String boneName,
        float tick
    )
    {
        return ModifierPerTargetTracks.resolveBindingBone(
            context, maps, instanceId, PARAM, bindingId, boneName, tick
        );
    }

    public static float resolvePoseBoneExtra(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String bindingId,
        String boneName,
        float tick
    )
    {
        return ModifierPerTargetTracks.resolvePoseBoneExtra(
            context, maps, instanceId, PARAM, bindingId, boneName, tick
        );
    }

    public static List<String> collectVisibleLimbPaths(
        ModifierKeyframeMaps maps,
        String instanceId,
        Set<String> formTargets
    )
    {
        return ModifierPerTargetTracks.collectVisibleLimbPaths(maps, instanceId, PARAM, formTargets);
    }

    public static List<String> collectVisibleBindingIds(Modifier modifier, ModifierKeyframeMaps maps)
    {
        return ModifierPerTargetTracks.collectVisibleBindingIds(modifier, maps, PARAM);
    }

    public static List<String> collectVisibleBindingBones(
        ModifierReplayBinding binding,
        ModifierKeyframeMaps maps,
        String instanceId
    )
    {
        return ModifierPerTargetTracks.collectVisibleBindingBones(binding, maps, instanceId, PARAM);
    }
}

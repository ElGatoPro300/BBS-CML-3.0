package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shake Phase extras under {@code phase/limb/…} (and later {@code phase/bindings/…}).
 * Empty channels resolve to {@code 0} — never the general {@code phase} default.
 */
public final class ModifierPhaseExtras
{
    private ModifierPhaseExtras()
    {
    }

    /**
     * Per-limb additive phase. Missing/empty channel → {@code 0}.
     */
    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String limbPath,
        float tick
    )
    {
        if (limbPath == null || limbPath.isEmpty())
        {
            return 0F;
        }

        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.phaseLimbPath(instanceId, bank, limbPath);

        return ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, 0F);
    }

    /**
     * Limb paths that warrant a Phase dope sheet: instance target filter members
     * plus any existing {@code phase/limb/…} channels (so keyed extras stay visible).
     */
    public static List<String> collectVisibleLimbPaths(
        ModifierKeyframeMaps maps,
        String instanceId,
        Set<String> formTargets
    )
    {
        Set<String> out = new HashSet<>();

        if (formTargets != null)
        {
            for (String raw : formTargets)
            {
                String normalized = ModifierTargetWeights.normalizeTargetId(raw);

                if (!normalized.isEmpty())
                {
                    out.add(normalized);
                }
            }
        }

        if (maps != null && instanceId != null && !instanceId.isEmpty())
        {
            ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isPhaseLimbPath(path))
                {
                    return;
                }

                String limbPath = ModifierKeyframePaths.extractPhaseLimbPath(path);
                KeyframeChannel<?> channel = maps.get(path);

                if (!limbPath.isEmpty() && channel != null)
                {
                    out.add(limbPath);
                }
            });
        }

        if (out.isEmpty())
        {
            return List.of();
        }

        List<String> sorted = new ArrayList<>(out);

        Collections.sort(sorted);

        return sorted;
    }
}

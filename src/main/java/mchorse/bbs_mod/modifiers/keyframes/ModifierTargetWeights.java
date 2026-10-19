package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.LimbTarget;
import mchorse.bbs_mod.modifiers.overrides.ModifierOverrides;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Resolves per-limb target weights (0…1) from form defaults and/or sparse
 * {@code targets/<limbPath>} float channels.
 */
public final class ModifierTargetWeights
{
    /** Checkbox on/off threshold (matches inspector tree). */
    public static final float ON_THRESHOLD = 0.5F;
    /** Id of the bone set of a modifier as a rule target. */
    public static final String TARGETS_PARAM = "targets";

    private ModifierTargetWeights()
    {
    }

    /**
     * Sorted limb paths under the active bank that warrant a Miembros companion
     * track (non-empty {@code targets/*} channel). Weight may be below
     * {@link #ON_THRESHOLD}; tree uncheck clears the channel instead.
     */
    public static List<String> collectVisibleKeyedLimbPaths(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return List.of();
        }

        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

        if (prefix.isEmpty())
        {
            return List.of();
        }

        List<String> limbPaths = new ArrayList<>();

        maps.forEachPath((path) ->
        {
            if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isTargetPath(path))
            {
                return;
            }

            String limbPath = ModifierKeyframePaths.extractTargetLimbPath(path);
            KeyframeChannel<?> channel = maps.get(path);

            if (limbPath.isEmpty() || channel == null || channel.isEmpty())
            {
                return;
            }

            limbPaths.add(limbPath);
        });

        if (limbPaths.isEmpty())
        {
            return List.of();
        }

        Collections.sort(limbPaths);

        return limbPaths;
    }

    public static float resolve(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String limbPath,
        float tick,
        Set<String> formTargets
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return resolve(context, maps, instanceId, bank, limbPath, tick, formTargets);
    }

    public static float resolve(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        String limbPath,
        float tick,
        Set<String> formTargets
    )
    {
        float formDefault = formDefaultWeight(formTargets, limbPath);
        String path = ModifierKeyframePaths.targetPath(instanceId, bank, limbPath);
        float weight = clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, formDefault));
        ModifierOverrides overrides = maps == null ? null : maps.getEvaluationOverrides();

        /* Variables rules come last: they decide the membership on top of the default and the keys. */
        return overrides == null ? weight : overrides.applyMembership(instanceId, TARGETS_PARAM, limbPath, weight);
    }

    /**
     * Form-tab default: {@code 1} when the canonical target id is in the
     * instance target set.
     */
    public static float formDefaultWeight(Set<String> targets, String limbPath)
    {
        if (targets == null || limbPath == null || limbPath.isEmpty())
        {
            return 0F;
        }

        return targets.contains(limbPath) ? 1F : 0F;
    }

    /**
     * Canonical limb paths to evaluate when baking playhead weights into the
     * instance target set (instance members + keyed {@code targets/} channels).
     */
    public static Set<String> collectCandidatePaths(
        Set<String> formTargets,
        ModifierKeyframeMaps maps,
        String instanceId
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return collectCandidatePaths(formTargets, maps, instanceId, bank);
    }

    public static Set<String> collectCandidatePaths(
        Set<String> formTargets,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank
    )
    {
        Set<String> out = new HashSet<>();

        if (formTargets != null)
        {
            for (String raw : formTargets)
            {
                String normalized = normalizeTargetId(raw);

                if (!normalized.isEmpty())
                {
                    out.add(normalized);
                }
            }
        }

        if (maps != null && instanceId != null && !instanceId.isEmpty() && bank != null)
        {
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isTargetPath(path))
                {
                    return;
                }

                String limbPath = ModifierKeyframePaths.extractTargetLimbPath(path);

                /* A cleared (unticked) bone leaves an empty channel until reload: not a candidate. */
                if (!limbPath.isEmpty() && maps.get(path) != null && !maps.get(path).isEmpty())
                {
                    out.add(limbPath);
                }
            });
        }

        return out.isEmpty() ? Collections.emptySet() : out;
    }

    /**
     * @return {@code raw} when it is a valid {@link LimbTarget} id, else an empty string
     */
    public static String normalizeTargetId(String raw)
    {
        return LimbTarget.parse(raw) == null ? "" : raw;
    }

    private static float clamp01(float value)
    {
        if (value <= 0F)
        {
            return 0F;
        }

        if (value >= 1F)
        {
            return 1F;
        }

        return value;
    }
}

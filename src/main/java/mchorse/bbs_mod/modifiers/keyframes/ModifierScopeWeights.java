package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Independent Form / Limb / Replay scope weights (0…1) within the active (or
 * explicit) keyframe bank. Channels may sum above 1 in effect — each path
 * (pose MTI vs Replay overlay) multiplies its own weight.
 *
 * <p>With no {@code scope/*} keys yet in that bank, missing values use the
 * instance {@link ModifierTargetFilter#getScope()} enum. Once any scope channel
 * is keyed, a missing/empty sibling falls back to {@code 0} (not the opposite
 * enum default).</p>
 */
public final class ModifierScopeWeights
{
    private static final float APPLY_EPSILON = 1.0E-5F;

    private ModifierScopeWeights()
    {
    }

    public static float applyEpsilon()
    {
        return APPLY_EPSILON;
    }

    public static float resolveForm(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return resolveForm(context, maps, instanceId, bank, tick, filter);
    }

    public static float resolveForm(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        ModifierTargetFilter filter
    )
    {
        float formDefault = fallbackFormWeight(maps, instanceId, bank, filter);
        String path = ModifierKeyframePaths.scopeFormPath(instanceId, bank);

        return ModifierTargetOverrides.applyWeight(
            maps, instanceId, ModifierTargetOverrides.WEIGHT_FORM, resolveScopeChannel(context, maps, path, tick, formDefault)
        );
    }

    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return resolveLimb(context, maps, instanceId, bank, tick, filter);
    }

    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        ModifierTargetFilter filter
    )
    {
        float limbDefault = fallbackLimbWeight(maps, instanceId, bank, filter);
        String path = ModifierKeyframePaths.scopeLimbPath(instanceId, bank);

        return ModifierTargetOverrides.applyWeight(
            maps, instanceId, ModifierTargetOverrides.WEIGHT_LIMB, resolveScopeChannel(context, maps, path, tick, limbDefault)
        );
    }

    public static float resolveReplay(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return resolveReplay(context, maps, instanceId, bank, tick, filter);
    }

    public static float resolveReplay(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        float tick,
        ModifierTargetFilter filter
    )
    {
        float replayDefault = fallbackReplayWeight(maps, instanceId, bank, filter);
        String path = ModifierKeyframePaths.scopeReplayPath(instanceId, bank);

        return ModifierTargetOverrides.applyWeight(
            maps, instanceId, ModifierTargetOverrides.WEIGHT_REPLAY, resolveScopeChannel(context, maps, path, tick, replayDefault)
        );
    }

    /**
     * Scope channels must not inherit {@link KeyframeChannel}'s hold of the
     * <em>first</em> key backward: a lone Form key later in the clip would
     * otherwise force {@code wForm=1} on earlier Limb-only ticks.
     */
    private static float resolveScopeChannel(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        float fallback
    )
    {
        if (maps != null && path != null && !path.isEmpty())
        {
            KeyframeChannel<?> channel = maps.get(path);

            if (channel != null && !channel.isEmpty())
            {
                float firstTick = channel.getKeyframes().get(0).getTick();

                if (tick < firstTick)
                {
                    return clamp01(fallback);
                }
            }
        }

        return clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, fallback));
    }

    public static float defaultFormWeight(ModifierTargetFilter filter)
    {
        if (filter == null)
        {
            return 1F;
        }

        ModifierScope scope = filter.getScope();

        if (scope == ModifierScope.LIMB || scope.isChannelOverlay())
        {
            return 0F;
        }

        return 1F;
    }

    public static float defaultLimbWeight(ModifierTargetFilter filter)
    {
        if (filter == null)
        {
            return 0F;
        }

        ModifierScope scope = filter.getScope();

        if (scope == ModifierScope.LIMB)
        {
            return 1F;
        }

        /* FORM, REPLAY, CLIP: limb strength off unless keyed. */
        return 0F;
    }

    public static float defaultReplayWeight(ModifierTargetFilter filter)
    {
        if (filter == null)
        {
            return 0F;
        }

        return filter.getScope() == ModifierScope.REPLAY ? 1F : 0F;
    }

    public static float fallbackFormWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return fallbackFormWeight(maps, instanceId, bank, filter);
    }

    public static float fallbackFormWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId, bank) ? 0F : defaultFormWeight(filter);
    }

    public static float fallbackLimbWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return fallbackLimbWeight(maps, instanceId, bank, filter);
    }

    public static float fallbackLimbWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId, bank) ? 0F : defaultLimbWeight(filter);
    }

    public static float fallbackReplayWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return fallbackReplayWeight(maps, instanceId, bank, filter);
    }

    public static float fallbackReplayWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId, bank) ? 0F : defaultReplayWeight(filter);
    }

    public static boolean hasAnyScopeKeys(ModifierKeyframeMaps maps, String instanceId)
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return hasAnyScopeKeys(maps, instanceId, bank);
    }

    public static boolean hasAnyScopeKeys(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || bank == null)
        {
            return false;
        }

        return isNonEmpty(maps.get(ModifierKeyframePaths.scopeFormPath(instanceId, bank)))
            || isNonEmpty(maps.get(ModifierKeyframePaths.scopeLimbPath(instanceId, bank)))
            || isNonEmpty(maps.get(ModifierKeyframePaths.scopeReplayPath(instanceId, bank)));
    }

    /**
     * Legacy Form/Limb exclusive snap (dominant wins). Prefer sampling real
     * resolved weights when Replay is in play.
     */
    public static float[] exclusivePair(float wForm, float wLimb)
    {
        if (wLimb > wForm)
        {
            return new float[] {0F, 1F};
        }

        return new float[] {1F, 0F};
    }

    private static boolean isNonEmpty(KeyframeChannel<?> channel)
    {
        return channel != null && !channel.isEmpty();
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

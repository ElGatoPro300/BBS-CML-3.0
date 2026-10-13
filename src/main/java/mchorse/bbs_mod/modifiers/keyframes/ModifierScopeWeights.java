package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Dual Form/Limb scope weights (0…1) within the active (or explicit) keyframe bank.
 *
 * <p>With no {@code scope/*} keys yet in that bank, missing values use the instance
 * {@link ModifierTargetFilter#getScope()} enum. Once either channel is keyed,
 * a missing/empty sibling falls back to {@code 0} (not the opposite enum
 * default) so a lone Limb key cannot inherit Form=1.</p>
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

        return resolveScopeChannel(context, maps, path, tick, formDefault);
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

        return resolveScopeChannel(context, maps, path, tick, limbDefault);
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

        if (scope == ModifierScope.LIMB || scope == ModifierScope.REPLAY)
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

        /* FORM and REPLAY: limb strength off unless keyed. */
        return 0F;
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

        KeyframeChannel<?> form = maps.get(ModifierKeyframePaths.scopeFormPath(instanceId, bank));
        KeyframeChannel<?> limb = maps.get(ModifierKeyframePaths.scopeLimbPath(instanceId, bank));

        return (form != null && !form.isEmpty()) || (limb != null && !limb.isEmpty());
    }

    public static float[] exclusivePair(float wForm, float wLimb)
    {
        if (wLimb > wForm)
        {
            return new float[] {0F, 1F};
        }

        return new float[] {1F, 0F};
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

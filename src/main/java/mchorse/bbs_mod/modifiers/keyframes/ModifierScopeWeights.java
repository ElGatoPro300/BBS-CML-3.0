package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

/**
 * Dual Form/Limb scope weights (0…1).
 *
 * <p>With no {@code scope/*} keys yet, missing values use the instance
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
        float formDefault = fallbackFormWeight(maps, instanceId, filter);
        String path = ModifierKeyframePaths.scopeFormPath(instanceId);

        return clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, formDefault));
    }

    public static float resolveLimb(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierTargetFilter filter
    )
    {
        float limbDefault = fallbackLimbWeight(maps, instanceId, filter);
        String path = ModifierKeyframePaths.scopeLimbPath(instanceId);

        return clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, limbDefault));
    }

    public static float defaultFormWeight(ModifierTargetFilter filter)
    {
        return filter != null && filter.getScope() == ModifierScope.LIMB ? 0F : 1F;
    }

    public static float defaultLimbWeight(ModifierTargetFilter filter)
    {
        return filter != null && filter.getScope() == ModifierScope.LIMB ? 1F : 0F;
    }

    public static float fallbackFormWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId) ? 0F : defaultFormWeight(filter);
    }

    public static float fallbackLimbWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId) ? 0F : defaultLimbWeight(filter);
    }

    public static boolean hasAnyScopeKeys(ModifierKeyframeMaps maps, String instanceId)
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        KeyframeChannel<?> form = maps.get(ModifierKeyframePaths.scopeFormPath(instanceId));
        KeyframeChannel<?> limb = maps.get(ModifierKeyframePaths.scopeLimbPath(instanceId));

        return (form != null && !form.isEmpty()) || (limb != null && !limb.isEmpty());
    }

    /**
     * Exclusive Form/Limb pair matching the dominant weight at a tick (no mixed).
     */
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

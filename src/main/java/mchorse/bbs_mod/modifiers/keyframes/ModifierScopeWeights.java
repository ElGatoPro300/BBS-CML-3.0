package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;

/**
 * Dual Form/Limb scope weights (0…1). Missing channels fall back to the
 * instance {@link ModifierTargetFilter#getScope()} enum.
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
        float formDefault = defaultFormWeight(filter);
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
        float formDefault = defaultLimbWeight(filter);
        String path = ModifierKeyframePaths.scopeLimbPath(instanceId);

        return clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, formDefault));
    }

    public static float defaultFormWeight(ModifierTargetFilter filter)
    {
        return filter != null && filter.getScope() == ModifierScope.LIMB ? 0F : 1F;
    }

    public static float defaultLimbWeight(ModifierTargetFilter filter)
    {
        return filter != null && filter.getScope() == ModifierScope.LIMB ? 1F : 0F;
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

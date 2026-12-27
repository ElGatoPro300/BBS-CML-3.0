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
        float formDefault = fallbackFormWeight(maps, instanceId, filter);
        String path = ModifierKeyframePaths.scopeFormPath(instanceId);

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
        float limbDefault = fallbackLimbWeight(maps, instanceId, filter);
        String path = ModifierKeyframePaths.scopeLimbPath(instanceId);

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
        float replayDefault = fallbackReplayWeight(maps, instanceId, filter);
        String path = ModifierKeyframePaths.scopeReplayPath(instanceId);

        return ModifierTargetOverrides.applyWeight(
            maps, instanceId, ModifierTargetOverrides.WEIGHT_REPLAY, resolveScopeChannel(context, maps, path, tick, replayDefault)
        );
    }

    /**
     * Scope channels hold their <em>first</em> key backward like every other channel: a lone key is the value of the
     * whole timeline, and only a second key makes it change.
     */
    private static float resolveScopeChannel(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        float fallback
    )
    {
        return clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, fallback));
    }

    /** @return the scope of what works in one at a time: the stored one, or the one the keyed weights give when only one of them acts */
    public static ModifierScope scope(ModifierKeyframeContext context, ModifierKeyframeMaps maps, String instanceId, float tick, ModifierTargetFilter filter)
    {
        ModifierScope stored = filter.getScope();

        if (maps == null || context == ModifierKeyframeContext.FORM_DEFAULTS || stored != ModifierScope.FORM && stored != ModifierScope.LIMB)
        {
            return stored;
        }

        boolean form = resolveForm(context, maps, instanceId, tick, filter) > APPLY_EPSILON;
        boolean limb = resolveLimb(context, maps, instanceId, tick, filter) > APPLY_EPSILON;

        return form != limb ? limb ? ModifierScope.LIMB : ModifierScope.FORM : stored;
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

    public static float fallbackReplayWeight(
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter
    )
    {
        return hasAnyScopeKeys(maps, instanceId) ? 0F : defaultReplayWeight(filter);
    }

    public static boolean hasAnyScopeKeys(
        ModifierKeyframeMaps maps,
        String instanceId
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return false;
        }

        return isNonEmpty(maps.get(ModifierKeyframePaths.scopeFormPath(instanceId)))
            || isNonEmpty(maps.get(ModifierKeyframePaths.scopeLimbPath(instanceId)))
            || isNonEmpty(maps.get(ModifierKeyframePaths.scopeReplayPath(instanceId)));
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

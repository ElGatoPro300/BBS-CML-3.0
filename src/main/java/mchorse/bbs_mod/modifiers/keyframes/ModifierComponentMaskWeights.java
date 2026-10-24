package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierTransformComponent;
import mchorse.bbs_mod.modifiers.overrides.ModifierTargetOverrides;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/**
 * Resolves per-component mask weights (0…1) from form defaults and/or sparse
 * {@code mask/<componentId>} float channels.
 */
public final class ModifierComponentMaskWeights
{
    private ModifierComponentMaskWeights()
    {
    }

    public static float resolve(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        String componentId,
        float tick,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);

        return resolve(context, maps, instanceId, bank, componentId, tick, mask, defaultsWhenEmpty);
    }

    public static float resolve(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank bank,
        String componentId,
        float tick,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty
    )
    {
        float formDefault = formDefaultWeight(mask, defaultsWhenEmpty, componentId);
        String path = ModifierKeyframePaths.maskPath(instanceId, bank, componentId);

        float keyed = clamp01(ModifierKeyframeResolver.resolveFloat(context, maps, path, tick, formDefault));

        return ModifierTargetOverrides.applyComponentMask(maps, instanceId, componentId, keyed);
    }

    public static ToDoubleFunction<String> resolver(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty
    )
    {
        ModifierKeyframeBank bank = maps == null
            ? ModifierKeyframeBank.COMPACT
            : maps.getActiveBank(instanceId);
        Map<String, Float> cache = new HashMap<>();

        return (componentId) ->
        {
            if (componentId == null || componentId.isEmpty())
            {
                return 0D;
            }

            Float cached = cache.get(componentId);

            if (cached != null)
            {
                return cached;
            }

            float weight = resolve(
                context, maps, instanceId, bank, componentId, tick, mask, defaultsWhenEmpty
            );

            cache.put(componentId, weight);

            return weight;
        };
    }

    public static Map<String, Float> resolveAllKnown(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float tick,
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty
    )
    {
        Map<String, Float> out = new HashMap<>();

        for (ModifierTransformComponent component : ModifierTransformComponent.ALL)
        {
            out.put(component.id, resolve(context, maps, instanceId, component.id, tick, mask, defaultsWhenEmpty));
        }

        return out;
    }

    private static float formDefaultWeight(
        ModifierComponentMask mask,
        List<String> defaultsWhenEmpty,
        String componentId
    )
    {
        if (mask == null || componentId == null || componentId.isEmpty())
        {
            return 0F;
        }

        Set<String> selected = mask.effectiveSelected(defaultsWhenEmpty);

        return selected.contains(componentId) ? 1F : 0F;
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

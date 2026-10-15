package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * S2 seed: when switching to an empty destination bank, insert one key per
 * channel at {@code tick} with values resolved from the source bank (2.2-like
 * single-sample seed — not a full curve clone; see blueprint S1 as future alt).
 */
public final class ModifierKeyframeBankSeeder
{
    private ModifierKeyframeBankSeeder()
    {
    }

    /**
     * If {@code dest} has no non-empty channels for {@code instanceId}, seed it
     * from {@code source} at {@code tick}. No-op when dest already has data.
     */
    public static void seedOnceIfEmpty(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank source,
        ModifierKeyframeBank dest,
        float tick,
        Modifier modifier,
        IModifierType type
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty()
            || source == null || dest == null || source == dest || modifier == null)
        {
            return;
        }

        if (maps.hasNonEmptyChannelsForBank(instanceId, dest))
        {
            return;
        }

        seedParams(context, maps, instanceId, source, dest, tick, modifier, type);
        seedScope(context, maps, instanceId, source, dest, tick, modifier, type);
        seedMask(context, maps, instanceId, source, dest, tick, modifier, type);
        seedTargets(context, maps, instanceId, source, dest, tick, modifier);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void seedParams(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank source,
        ModifierKeyframeBank dest,
        float tick,
        Modifier modifier,
        IModifierType type
    )
    {
        List<String> params = type == null ? List.of() : type.getAnimatableParams();

        if (params == null)
        {
            return;
        }

        for (String paramId : params)
        {
            if (paramId == null || paramId.isEmpty())
            {
                continue;
            }

            BaseValue field = modifier.get(paramId);

            if (!(field instanceof BaseKeyframeFactoryValue<?> factoryValue))
            {
                continue;
            }

            String sourcePath = ModifierKeyframePaths.path(instanceId, source, paramId);
            String destPath = ModifierKeyframePaths.path(instanceId, dest, paramId);
            Object fallback = factoryValue.get();
            Object value = fallback;
            KeyframeChannel sourceChannel = maps.get(sourcePath);

            if (sourceChannel != null && !sourceChannel.isEmpty())
            {
                Object interpolated = sourceChannel.interpolate(tick, fallback);

                if (interpolated != null)
                {
                    value = interpolated;
                }
            }

            KeyframeChannel destChannel = maps.getOrCreate(destPath, factoryValue.getFactory());

            if (destChannel != null && destChannel.isEmpty() && value != null)
            {
                destChannel.insert(tick, value, false);
            }
        }
    }

    private static void seedScope(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank source,
        ModifierKeyframeBank dest,
        float tick,
        Modifier modifier,
        IModifierType type
    )
    {
        if (type == null || !type.supportsKeyedScopeWeights())
        {
            return;
        }

        ModifierTargetFilter filter = modifier.targetFilter;
        float wForm = ModifierScopeWeights.resolveForm(context, maps, instanceId, source, tick, filter);
        float wLimb = ModifierScopeWeights.resolveLimb(context, maps, instanceId, source, tick, filter);
        float wReplay = ModifierScopeWeights.resolveReplay(context, maps, instanceId, source, tick, filter);

        insertFloatIfEmpty(
            maps,
            ModifierKeyframePaths.scopeFormPath(instanceId, dest),
            tick,
            wForm
        );
        insertFloatIfEmpty(
            maps,
            ModifierKeyframePaths.scopeLimbPath(instanceId, dest),
            tick,
            wLimb
        );
        insertFloatIfEmpty(
            maps,
            ModifierKeyframePaths.scopeReplayPath(instanceId, dest),
            tick,
            wReplay
        );
    }

    private static void seedMask(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank source,
        ModifierKeyframeBank dest,
        float tick,
        Modifier modifier,
        IModifierType type
    )
    {
        if (type == null)
        {
            return;
        }

        Set<String> componentIds = new HashSet<>();
        ModifierScope scope = modifier.targetFilter.getScope();
        List<String> options = type.getComponentMaskOptions(scope);
        List<String> defaults = type.getDefaultComponentMask();
        List<String> animatable = type.getAnimatableMaskComponents();

        if (options != null)
        {
            componentIds.addAll(options);
        }

        if (defaults != null)
        {
            componentIds.addAll(defaults);
        }

        if (animatable != null)
        {
            componentIds.addAll(animatable);
        }

        ModifierComponentMask mask = modifier.componentMask;
        List<String> defaultsWhenEmpty = defaults == null ? List.of() : defaults;

        for (String componentId : componentIds)
        {
            if (componentId == null || componentId.isEmpty())
            {
                continue;
            }

            float value = ModifierComponentMaskWeights.resolve(
                context, maps, instanceId, source, componentId, tick, mask, defaultsWhenEmpty
            );

            insertFloatIfEmpty(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, dest, componentId),
                tick,
                value
            );
        }
    }

    private static void seedTargets(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierKeyframeBank source,
        ModifierKeyframeBank dest,
        float tick,
        Modifier modifier
    )
    {
        Set<String> formTargets = modifier.targetFilter.targets.get();
        Set<String> limbPaths = ModifierTargetWeights.collectCandidatePaths(
            formTargets, maps, instanceId, source
        );
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, source);

        maps.forEachPath(path ->
        {
            if (path != null && path.startsWith(prefix) && ModifierKeyframePaths.isTargetPath(path))
            {
                String limbPath = ModifierKeyframePaths.extractTargetLimbPath(path);

                if (!limbPath.isEmpty())
                {
                    limbPaths.add(limbPath);
                }
            }
        });

        for (String limbPath : limbPaths)
        {
            if (limbPath == null || limbPath.isEmpty())
            {
                continue;
            }

            float value = ModifierTargetWeights.resolve(
                context, maps, instanceId, source, limbPath, tick, formTargets
            );

            insertFloatIfEmpty(
                maps,
                ModifierKeyframePaths.targetPath(instanceId, dest, limbPath),
                tick,
                value
            );
        }
    }

    @SuppressWarnings("unchecked")
    private static void insertFloatIfEmpty(
        ModifierKeyframeMaps maps,
        String path,
        float tick,
        float value
    )
    {
        if (path == null || path.isEmpty())
        {
            return;
        }

        KeyframeChannel<Float> channel =
            (KeyframeChannel<Float>) maps.getOrCreate(path, KeyframeFactories.FLOAT);

        if (channel != null && channel.isEmpty())
        {
            channel.insert(tick, value, false);
        }
    }
}

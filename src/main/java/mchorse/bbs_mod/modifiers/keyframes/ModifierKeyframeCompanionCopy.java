package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.ModifierComponentMask;
import mchorse.bbs_mod.modifiers.model.ModifierScope;
import mchorse.bbs_mod.modifiers.model.ModifierTargetFilter;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Copies / seeds inspector-only companion channels ({@code scope/*},
 * {@code mask/*}, {@code targets/*}, {@code replay/*}, phase extras) by
 * sampling resolved weights at a source tick.
 *
 * <p>Used when dope-track keys are duplicated/pasted ({@link #copyTick}) or
 * when a column-anchor insert must pin companions at the new tick
 * ({@link #seedMissingAtTick}).</p>
 *
 * <p>Scope copies the resolved Form / Limb / Replay weights at the source tick
 * (independent multipliers; may be mixed).</p>
 */
public final class ModifierKeyframeCompanionCopy
{
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierKeyframeCompanionCopy()
    {
    }

    public static void copyTick(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        ModifierComponentMask componentMask,
        float sourceTick,
        float destTick
    )
    {
        if (Math.abs(sourceTick - destTick) <= TICK_EPSILON)
        {
            return;
        }

        transferAt(
            context, maps, instanceId, type, filter, componentMask,
            sourceTick, destTick, false
        );
    }

    /**
     * Pin missing companion keys at {@code tick} (column-anchor insert).
     * Samples resolved weights at that tick; skips paths that already have a
     * key there.
     */
    public static void seedMissingAtTick(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        ModifierComponentMask componentMask,
        float tick
    )
    {
        transferAt(
            context, maps, instanceId, type, filter, componentMask,
            tick, tick, true
        );
    }

    private static void transferAt(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        ModifierComponentMask componentMask,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        if (type != null && type.supportsKeyedScopeWeights())
        {
            copyFloatPath(
                maps,
                ModifierKeyframePaths.scopeFormPath(instanceId, bank),
                ModifierScopeWeights.resolveForm(context, maps, instanceId, sourceTick, filter),
                sourceTick,
                destTick,
                seedOnlyMissing
            );
            copyFloatPath(
                maps,
                ModifierKeyframePaths.scopeLimbPath(instanceId, bank),
                ModifierScopeWeights.resolveLimb(context, maps, instanceId, sourceTick, filter),
                sourceTick,
                destTick,
                seedOnlyMissing
            );
            copyFloatPath(
                maps,
                ModifierKeyframePaths.scopeReplayPath(instanceId, bank),
                ModifierScopeWeights.resolveReplay(context, maps, instanceId, sourceTick, filter),
                sourceTick,
                destTick,
                seedOnlyMissing
            );
        }

        copyMaskCompanions(
            context, maps, instanceId, type, filter, componentMask,
            sourceTick, destTick, seedOnlyMissing
        );
        copyTargetCompanions(
            context, maps, instanceId, filter, sourceTick, destTick, seedOnlyMissing
        );
        copyReplayCompanions(
            context, maps, instanceId, sourceTick, destTick, seedOnlyMissing
        );
        copyPerTargetTracks(
            context, maps, instanceId, type, filter, sourceTick, destTick, seedOnlyMissing
        );
    }

    private static void copyPerTargetTracks(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        Set<String> formTargets = filter == null ? Set.of() : filter.targets.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        if (type == null)
        {
            return;
        }

        for (String param : type.getPerTargetParams())
        {
            if (ModifierKeyframePaths.isInvalidParam(param))
            {
                continue;
            }

            for (String limbPath : ModifierPerTargetTracks.collectVisibleLimbPaths(maps, instanceId, param, formTargets))
            {
                copySparsePhasePath(
                    maps,
                    ModifierKeyframePaths.perTargetLimbPath(instanceId, bank, param, limbPath),
                    ModifierPerTargetTracks.resolveLimb(context, maps, instanceId, param, limbPath, sourceTick),
                    sourceTick,
                    destTick,
                    seedOnlyMissing
                );
            }

            /* Binding / pose-bone keys: copy any existing <param>/bindings channels. */
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

            maps.forEachPath((path) ->
            {
                if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isPerTargetBindingPath(path, param))
                {
                    return;
                }

                float value = ModifierKeyframeResolver.resolveFloat(context, maps, path, sourceTick, 0F);

                copySparsePhasePath(maps, path, value, sourceTick, destTick, seedOnlyMissing);
            });
        }
    }

    private static void copySparsePhasePath(
        ModifierKeyframeMaps maps,
        String path,
        float value,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        KeyframeChannel<?> existing = maps.get(path);

        if ((existing == null || existing.isEmpty()) && value == 0F)
        {
            return;
        }

        copyFloatPath(maps, path, value, sourceTick, destTick, seedOnlyMissing);
    }

    private static void copyReplayCompanions(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix) || !ModifierKeyframePaths.isReplayPath(path))
            {
                return;
            }

            float value = ModifierKeyframeResolver.resolveFloat(
                context, maps, path, sourceTick, 1F
            );

            copyFloatPath(maps, path, value, sourceTick, destTick, seedOnlyMissing);
        });
    }

    private static void copyMaskCompanions(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        ModifierTargetFilter filter,
        ModifierComponentMask componentMask,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        Set<String> componentIds = new HashSet<>();

        if (type != null)
        {
            ModifierScope scope = filter == null ? ModifierScope.FORM : filter.getScope();
            List<String> options = type.getComponentMaskOptions(scope);

            if (options != null)
            {
                componentIds.addAll(options);
            }

            List<String> animatable = type.getAnimatableMaskComponents();

            if (animatable != null)
            {
                componentIds.addAll(animatable);
            }

            List<String> defaults = type.getDefaultComponentMask();

            if (defaults != null)
            {
                componentIds.addAll(defaults);
            }
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

        maps.forEachPath(path ->
        {
            if (path != null && path.startsWith(prefix) && ModifierKeyframePaths.isMaskPath(path))
            {
                String componentId = ModifierKeyframePaths.extractMaskComponentId(path);

                if (!componentId.isEmpty())
                {
                    componentIds.add(componentId);
                }
            }
        });

        List<String> defaultsWhenEmpty = type == null ? List.of() : type.getDefaultComponentMask();

        for (String componentId : componentIds)
        {
            if (componentId == null || componentId.isEmpty())
            {
                continue;
            }

            float value = ModifierComponentMaskWeights.resolve(
                context,
                maps,
                instanceId,
                componentId,
                sourceTick,
                componentMask,
                defaultsWhenEmpty
            );

            copyFloatPath(
                maps,
                ModifierKeyframePaths.maskPath(instanceId, bank, componentId),
                value,
                sourceTick,
                destTick,
                seedOnlyMissing
            );
        }
    }

    private static void copyTargetCompanions(
        ModifierKeyframeContext context,
        ModifierKeyframeMaps maps,
        String instanceId,
        ModifierTargetFilter filter,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        Set<String> limbPaths = new HashSet<>();
        Set<String> formTargets = filter == null ? Set.of() : filter.targets.get();
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, bank);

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

        if (formTargets != null)
        {
            limbPaths.addAll(formTargets);
        }

        for (String limbPath : limbPaths)
        {
            if (limbPath == null || limbPath.isEmpty())
            {
                continue;
            }

            float value = ModifierTargetWeights.resolve(
                context,
                maps,
                instanceId,
                limbPath,
                sourceTick,
                formTargets
            );

            copyFloatPath(
                maps,
                ModifierKeyframePaths.targetPath(instanceId, bank, limbPath),
                value,
                sourceTick,
                destTick,
                seedOnlyMissing
            );
        }
    }

    @SuppressWarnings("unchecked")
    private static void copyFloatPath(
        ModifierKeyframeMaps maps,
        String path,
        float value,
        float sourceTick,
        float destTick,
        boolean seedOnlyMissing
    )
    {
        if (path == null || path.isEmpty())
        {
            return;
        }

        /* Only a companion that is keyed already follows the key: a channel is created by the user (ticking a bone, keying a weight),
         * never by duplicating a key, or tracks and keys nobody made would appear and change the scope between keys */
        KeyframeChannel<Float> channel = (KeyframeChannel<Float>) maps.get(path);

        if (channel == null || channel.isEmpty())
        {
            return;
        }

        if (seedOnlyMissing && findKeyAt(channel, destTick) != null)
        {
            return;
        }

        Keyframe<Float> sourceKey = findKeyAt(channel, sourceTick);
        int index = channel.insert(destTick, value, false);
        Keyframe<Float> inserted = channel.get(index);

        if (inserted != null && sourceKey != null && Math.abs(sourceTick - destTick) > TICK_EPSILON)
        {
            inserted.copyOverExtra(sourceKey);
        }
    }

    private static Keyframe<Float> findKeyAt(KeyframeChannel<Float> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        for (Keyframe<Float> keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }
}

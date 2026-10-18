package mchorse.bbs_mod.modifiers.keyframes;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.settings.values.base.BaseValue;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.List;
import java.util.Set;

/**
 * Keeps expanded multi-track <em>columns</em> coherent: the package
 * ({@code enabled}) parent key and dope-track children ({@link IModifierType#getDopeTrackParams()})
 * share ticks.
 *
 * <ul>
 *   <li>Moving the parent moves dope children at that tick (S1 merge: incoming wins).</li>
 *   <li>Moving a child ensures a bound parent at the destination; orphan parents drop.</li>
 *   <li>Deleting the parent deletes dope children at that tick.</li>
 *   <li>Inserting a parent seeds missing dope children; inserting a child seeds parent.</li>
 * </ul>
 *
 * <p>Inspector-only companions ({@code scope/*}, {@code mask/*}, {@code targets/*})
 * move with the <em>parent</em> column only (child moves leave dest chrome — C1).</p>
 */
public final class ModifierKeyframeColumnSync
{
    public static final String PACKAGE_PARAM = "enabled";
    private static final float TICK_EPSILON = 1.0E-4F;

    private ModifierKeyframeColumnSync()
    {
    }

    public static boolean isPackageParam(String paramId)
    {
        return PACKAGE_PARAM.equals(paramId);
    }

    /**
     * Folded multi-track package (ex-compact): the type's compact param
     * ({@link IModifierType#getCompactParam()}) backs the visible parent row and
     * is the column anchor while the group is collapsed.
     */
    public static boolean isCompactVisibleParam(
        IModifierType type,
        String paramId,
        boolean trackGroupCollapsed
    )
    {
        if (!trackGroupCollapsed || paramId == null)
        {
            return false;
        }

        return compactParam(type).equals(paramId);
    }

    /**
     * Dope track that backs the folded parent row (empty when none).
     */
    public static String compactParam(IModifierType type)
    {
        String compact = type == null ? "" : type.getCompactParam();

        if (compact != null && !compact.isEmpty())
        {
            return compact;
        }

        List<String> dope = dopeParams(type);

        return dope.isEmpty() ? "" : dope.get(0);
    }

    public static boolean isColumnAnchorParam(
        IModifierType type,
        String paramId,
        boolean trackGroupCollapsed
    )
    {
        return isPackageParam(paramId)
            || isCompactVisibleParam(type, paramId, trackGroupCollapsed);
    }

    public static void moveChildrenWithParent(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float fromTick,
        float diff
    )
    {
        moveDopeParamsExcept(maps, instanceId, type, fromTick, diff, Set.of());
    }

    /**
     * Move dope keys at {@code fromTick} except {@code excludeParamId} (the
     * sheet already being shifted by {@code setTickBy}).
     */
    public static void moveOtherDopeParams(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        String excludeParamId,
        float fromTick,
        float diff
    )
    {
        moveDopeParamsExcept(
            maps, instanceId, type, fromTick, diff,
            excludeParamId == null || excludeParamId.isEmpty()
                ? Set.of()
                : Set.of(excludeParamId)
        );
    }

    /**
     * Move dope column keys at {@code fromTick} by {@code diff}, skipping params
     * already in the multi-selection (those are shifted by {@code setTickBy} —
     * moving them here would double-apply the delta).
     */
    public static void moveDopeParamsExcept(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float fromTick,
        float diff,
        Set<String> excludeParamIds
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || Math.abs(diff) <= TICK_EPSILON)
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        float toTick = fromTick + diff;
        Set<String> skip = excludeParamIds == null ? Set.of() : excludeParamIds;

        for (String paramId : dopeParams(type))
        {
            if (skip.contains(paramId))
            {
                continue;
            }

            moveKeyAt(maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId)), fromTick, toTick);
        }
    }

    /**
     * Remove dope keys at {@code tick} except {@code excludeParamId} (already
     * removed by the visible sheet delete).
     */
    public static void removeOtherDopeParams(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        String excludeParamId,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String paramId : dopeParams(type))
        {
            if (paramId.equals(excludeParamId))
            {
                continue;
            }

            removeKeyAt(maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId)), tick);
        }
    }

    /**
     * After parent key landed on {@code toTick}: drop duplicate keys at that
     * tick on package + dope channels, keeping {@code keepPackage} on the
     * package channel when provided (S1 incoming wins).
     */
    public static void coalesceColumnAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float toTick,
        Keyframe<?> keepPackage
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        coalesceKeep(
            maps.get(ModifierKeyframePaths.path(instanceId, bank, PACKAGE_PARAM)),
            toTick,
            keepPackage
        );

        for (String paramId : dopeParams(type))
        {
            coalesceKeep(
                maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId)),
                toTick,
                null
            );
        }
    }

    public static void removeChildrenWithParent(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String paramId : dopeParams(type))
        {
            removeKeyAt(maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId)), tick);
        }
    }

    /**
     * After a dope child is removed or moved away: drop package key if no
     * dope children remain at {@code tick}.
     */
    public static void removeOrphanParent(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        if (hasDopeKeyAt(maps, instanceId, type, tick))
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        removeKeyAt(maps.get(ModifierKeyframePaths.path(instanceId, bank, PACKAGE_PARAM)), tick);
    }

    /**
     * Ensure a package parent exists at {@code tick} (child move / insert bind).
     */
    public static void ensureParentAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        Modifier modifier,
        float tick
    )
    {
        ensureKeyAt(maps, instanceId, modifier, PACKAGE_PARAM, tick);
    }

    /**
     * Ensure {@code paramId} has a key at {@code tick}, seeded with the value its
     * curve already has there (or the field default), so the curve is unchanged.
     */
    public static void ensureKeyAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        Modifier modifier,
        String paramId,
        float tick
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || modifier == null
            || paramId == null || paramId.isEmpty())
        {
            return;
        }

        BaseValue enabledField = modifier.get(paramId);

        if (!(enabledField instanceof BaseKeyframeFactoryValue<?> factoryValue))
        {
            return;
        }

        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);
        String path = ModifierKeyframePaths.path(instanceId, bank, paramId);
        @SuppressWarnings({"rawtypes", "unchecked"})
        KeyframeChannel channel = maps.getOrCreate(path, factoryValue.getFactory());

        if (channel == null || hasKeyAt(channel, tick))
        {
            return;
        }

        Object fallback = factoryValue.get();
        Object value = fallback;
        Object interpolated = channel.isEmpty() ? null : channel.interpolate(tick, fallback);

        if (interpolated != null)
        {
            value = interpolated;
        }

        if (value != null)
        {
            channel.insert(tick, value, false);
        }
    }

    /**
     * After insert: package (or folded compact-visible) seeds missing dope
     * siblings; a dope child seeds missing {@code enabled} parent.
     *
     * @param trackGroupCollapsed when true, the first dope param is the
     *                            visible package row and acts as a column
     *                            anchor (same seed as {@code enabled}).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void ensureColumnOnInsert(
        ModifierKeyframeMaps maps,
        String instanceId,
        Modifier modifier,
        IModifierType type,
        String insertedParamId,
        float tick,
        boolean trackGroupCollapsed
    )
    {
        if (maps == null || instanceId == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        boolean columnAnchor = isPackageParam(insertedParamId)
            || isCompactVisibleParam(type, insertedParamId, trackGroupCollapsed);

        if (columnAnchor)
        {
            seedMissingDopeAt(maps, instanceId, modifier, type, tick);

            if (!isPackageParam(insertedParamId))
            {
                ensureParentAt(maps, instanceId, modifier, tick);
            }

            return;
        }

        if (!dopeParams(type).contains(insertedParamId))
        {
            return;
        }

        ensureParentAt(maps, instanceId, modifier, tick);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void seedMissingDopeAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        Modifier modifier,
        IModifierType type,
        float tick
    )
    {
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String paramId : dopeParams(type))
        {
            BaseValue field = modifier.get(paramId);

            if (!(field instanceof BaseKeyframeFactoryValue<?> factoryValue))
            {
                continue;
            }

            String path = ModifierKeyframePaths.path(instanceId, bank, paramId);
            KeyframeChannel channel = maps.getOrCreate(path, factoryValue.getFactory());

            if (channel == null || hasKeyAt(channel, tick))
            {
                continue;
            }

            Object fallback = factoryValue.get();
            Object value = fallback;
            Object interpolated = channel.isEmpty()
                ? null
                : channel.interpolate(tick, fallback);

            if (interpolated != null)
            {
                value = interpolated;
            }

            if (value != null)
            {
                channel.insert(tick, value, false);
            }
        }
    }

    private static boolean hasDopeKeyAt(
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        float tick
    )
    {
        ModifierKeyframeBank bank = maps.getActiveBank(instanceId);

        for (String paramId : dopeParams(type))
        {
            if (hasKeyAt(maps.get(ModifierKeyframePaths.path(instanceId, bank, paramId)), tick))
            {
                return true;
            }
        }

        return false;
    }

    private static List<String> dopeParams(IModifierType type)
    {
        if (type == null)
        {
            return List.of("amount", "speed");
        }

        List<String> dope = type.getDopeTrackParams();

        if (dope != null && !dope.isEmpty())
        {
            return dope;
        }

        return List.of("amount", "speed");
    }

    /**
     * Moves key at {@code fromTick} to {@code toTick}. Does <em>not</em> coalesce
     * same-tick duplicates — that runs on drag submit / dirty commit so live
     * drag can pass over another key without deleting it mid-gesture.
     */
    private static void moveKeyAt(KeyframeChannel<?> channel, float fromTick, float toTick)
    {
        Keyframe<?> key = findKeyAt(channel, fromTick);

        if (key == null)
        {
            return;
        }

        key.setTick(toTick, false);
        channel.sort();
    }

    /**
     * At {@code tick}, keep {@code keep} (or the last key if null) and remove
     * other keys sharing that tick (S1 / mask-target union uses keep=incoming).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void coalesceKeep(KeyframeChannel<?> channel, float tick, Keyframe<?> keep)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        Keyframe<?> preferred = keep;

        if (preferred == null)
        {
            for (Keyframe<?> keyframe : channel.getKeyframes())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
                {
                    preferred = keyframe;
                }
            }
        }

        if (preferred == null)
        {
            return;
        }

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            Keyframe<?> keyframe = channel.getKeyframes().get(i);

            if (keyframe != null
                && keyframe != preferred
                && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                /* Sparse mask/targets: when keep is null we already preferred
                 * the last (incoming) key; dropping earlier = incoming wins.
                 * Silent: coalesce runs inside cache/submit (or dirty nudge);
                 * notifying here would cache mid-merge "two keys at dest" as
                 * undo oldValue and break Ctrl+Z. */
                channel.remove(i, false);
            }
        }
    }

    private static void removeKeyAt(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return;
        }

        for (int i = channel.getKeyframes().size() - 1; i >= 0; i--)
        {
            Keyframe<?> keyframe = channel.getKeyframes().get(i);

            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                /* Silent: callers run inside cache/submit (dope delete) or
                 * already own undo; notifying would split/poison history. */
                channel.remove(i, false);
            }
        }
    }

    private static boolean hasKeyAt(KeyframeChannel<?> channel, float tick)
    {
        return findKeyAt(channel, tick) != null;
    }

    private static Keyframe<?> findKeyAt(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        for (Keyframe<?> keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }
}

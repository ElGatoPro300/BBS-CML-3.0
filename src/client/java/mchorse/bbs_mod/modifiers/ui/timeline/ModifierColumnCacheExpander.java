package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Undo cache expander (option A): snapshots <em>all</em> dope sheets and
 * inspector companion channels for the selected modifier instance so merge
 * and delete undo/redo cannot restore a parent without its children (or the
 * reverse), including last-child delete that drops companions.
 *
 * <p>{@code channel.toData()} is whole-channel; including every instance dope
 * sheet (not only keys at the selected tick) is required when dragging a
 * parent onto another column that has keys only at the destination tick.</p>
 */
public final class ModifierColumnCacheExpander implements UIKeyframes.CacheSheetExpander
{
    private final Supplier<ModifierKeyframeMaps> maps;
    private final Supplier<ModifierTrackListModel> trackModel;

    public ModifierColumnCacheExpander(
        Supplier<ModifierKeyframeMaps> maps,
        Supplier<ModifierTrackListModel> trackModel
    )
    {
        this.maps = maps;
        this.trackModel = trackModel;
    }

    @Override
    public void contributeSheets(List<UIKeyframeSheet> allSheets, List<UIKeyframeSheet> into)
    {
        if (allSheets == null || into == null)
        {
            return;
        }

        Set<String> instances = new HashSet<>();

        for (UIKeyframeSheet sheet : allSheets)
        {
            if (sheet == null || !sheet.selection.hasAny())
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (instanceId.isEmpty() || paramId.isEmpty())
            {
                continue;
            }

            if (ModifierKeyframeColumnSync.isPackageParam(paramId) || isDopeParam(typeFor(instanceId), paramId))
            {
                instances.add(instanceId);
            }
        }

        if (instances.isEmpty())
        {
            return;
        }

        for (UIKeyframeSheet other : allSheets)
        {
            if (other == null)
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(other.id);
            String paramId = ModifierKeyframePaths.extractParamId(other.id);

            if (!instances.contains(instanceId))
            {
                continue;
            }

            IModifierType type = typeFor(instanceId);

            if (ModifierKeyframeColumnSync.isPackageParam(paramId) || isDopeParam(type, paramId))
            {
                into.add(other);
            }
        }
    }

    @Override
    public List<KeyframeChannel<?>> extraChannels(List<UIKeyframeSheet> allSheets)
    {
        ModifierKeyframeMaps maps = this.maps == null ? null : this.maps.get();

        if (maps == null || allSheets == null)
        {
            return List.of();
        }

        /*
         * Companions for any selected package OR dope sheet of the instance —
         * last-child delete drops companions via CompanionRemove and must
         * share BEFORE/AFTER with the visible remove (not only parent-drag).
         */
        Set<String> columnInstances = new HashSet<>();

        for (UIKeyframeSheet sheet : allSheets)
        {
            if (sheet == null || !sheet.selection.hasAny())
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (instanceId.isEmpty() || paramId.isEmpty())
            {
                continue;
            }

            if (ModifierKeyframeColumnSync.isPackageParam(paramId) || isDopeParam(typeFor(instanceId), paramId))
            {
                columnInstances.add(instanceId);
            }
        }

        if (columnInstances.isEmpty())
        {
            return List.of();
        }

        Set<KeyframeChannel<?>> channels = new HashSet<>();

        for (String instanceId : columnInstances)
        {
            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));

            maps.forEachPath(path ->
            {
                if (path == null || !path.startsWith(prefix))
                {
                    return;
                }

                if (!ModifierKeyframePaths.isScopePath(path)
                    && !ModifierKeyframePaths.isMaskPath(path)
                    && !ModifierKeyframePaths.isTargetPath(path)
                    && !ModifierKeyframePaths.isReplayPath(path)
                    && !ModifierKeyframePaths.isFloatCompanionPath(path))
                {
                    return;
                }

                KeyframeChannel<?> channel = maps.get(path);

                /* Include empty channels too if present — merge may clear them. */
                if (channel != null)
                {
                    channels.add(channel);
                }
            });
        }

        return new ArrayList<>(channels);
    }

    @Override
    public void contributeFocusedSheet(
        UIKeyframeSheet focus,
        List<UIKeyframeSheet> allSheets,
        List<UIKeyframeSheet> into
    )
    {
        if (focus == null || allSheets == null || into == null)
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(focus.id);
        String paramId = ModifierKeyframePaths.extractParamId(focus.id);

        if (instanceId.isEmpty() || paramId.isEmpty())
        {
            return;
        }

        if (!ModifierKeyframeColumnSync.isPackageParam(paramId)
            && !isDopeParam(typeFor(instanceId), paramId))
        {
            return;
        }

        IModifierType type = typeFor(instanceId);

        for (UIKeyframeSheet other : allSheets)
        {
            if (other == null)
            {
                continue;
            }

            String otherId = ModifierKeyframePaths.extractInstanceId(other.id);
            String otherParam = ModifierKeyframePaths.extractParamId(other.id);

            if (!instanceId.equals(otherId))
            {
                continue;
            }

            if (ModifierKeyframeColumnSync.isPackageParam(otherParam) || isDopeParam(type, otherParam))
            {
                into.add(other);
            }
        }
    }

    @Override
    public List<KeyframeChannel<?>> extraChannelsFocused(
        UIKeyframeSheet focus,
        List<UIKeyframeSheet> allSheets
    )
    {
        ModifierKeyframeMaps maps = this.maps == null ? null : this.maps.get();

        if (maps == null || focus == null)
        {
            return List.of();
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(focus.id);
        String paramId = ModifierKeyframePaths.extractParamId(focus.id);

        if (instanceId.isEmpty() || paramId.isEmpty())
        {
            return List.of();
        }

        if (!ModifierKeyframeColumnSync.isPackageParam(paramId)
            && !isDopeParam(typeFor(instanceId), paramId))
        {
            return List.of();
        }

        Set<KeyframeChannel<?>> channels = new HashSet<>();
        String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));

        maps.forEachPath(path ->
        {
            if (path == null || !path.startsWith(prefix))
            {
                return;
            }

            if (!ModifierKeyframePaths.isScopePath(path)
                && !ModifierKeyframePaths.isMaskPath(path)
                && !ModifierKeyframePaths.isTargetPath(path)
                && !ModifierKeyframePaths.isReplayPath(path)
                && !ModifierKeyframePaths.isFloatCompanionPath(path))
            {
                return;
            }

            KeyframeChannel<?> channel = maps.get(path);

            if (channel != null)
            {
                channels.add(channel);
            }
        });

        return new ArrayList<>(channels);
    }

    private IModifierType typeFor(String instanceId)
    {
        ModifierTrackListModel model = this.trackModel == null ? null : this.trackModel.get();
        Modifier modifier = model == null ? null : model.findModifier(instanceId);

        return modifier == null ? null : ModifierRegistry.INSTANCE.get(modifier.getType());
    }

    private static boolean isDopeParam(IModifierType type, String paramId)
    {
        if (paramId == null || paramId.isEmpty() || ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            return false;
        }

        if (paramId.startsWith("mask/")
            || paramId.startsWith("scope/")
            || paramId.startsWith("targets/")
            || ModifierKeyframePaths.isFloatCompanionParam(paramId)
            || paramId.startsWith("replay/"))
        {
            return false;
        }

        List<String> dope = type == null ? List.of("amount", "speed") : type.getDopeTrackParams();

        if (dope == null || dope.isEmpty())
        {
            return "amount".equals(paramId) || "speed".equals(paramId);
        }

        return dope.contains(paramId);
    }
}

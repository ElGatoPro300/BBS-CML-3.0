package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.modifiers.keyframes.ModifierColumnInvariant;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionMove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeCompanionRemove;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.keyframes.ModifierReplayCompanionWeights;
import mchorse.bbs_mod.modifiers.keyframes.ModifierScopeChannelSeeder;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.modifiers.registry.IModifierType;
import mchorse.bbs_mod.modifiers.registry.ModifierRegistry;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Synchronizes dope-sheet keyframe paste, move, insert, delete, bulk tick mutations,
 * and column merges for {@link UIModifiersTimelineView}.
 */
final class ModifierTimelineDopeSync
{
    private final UIModifiersTimelineView view;
    private final ModifierTimelineHost host;
    private final ModifierTrackListModel trackModel;
    /** Parents ({@code instanceId@tick}) seeded under a child while it is being dragged. */
    private final Set<String> dragSeededParents = new HashSet<>();

    ModifierTimelineDopeSync(
        UIModifiersTimelineView view,
        ModifierTimelineHost host,
        ModifierTrackListModel trackModel
    )
    {
        this.view = view;
        this.host = host;
        this.trackModel = trackModel;
    }

    void onKeyPasted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (!isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierColumnInvariant.afterPaste(
            this.host.getKeyframeContext(),
            maps,
            instanceId,
            type,
            modifier.targetFilter,
            modifier.componentMask,
            modifier,
            paramId,
            sourceTick,
            destTick
        );
        this.host.onModified();
    }

    void onBulkTickMutation()
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || this.trackModel == null || this.view.keyframeEditor == null)
        {
            return;
        }

        Set<String> repaired = new HashSet<>();

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null)
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

            if (instanceId.isEmpty() || !repaired.add(instanceId))
            {
                continue;
            }

            Modifier modifier = this.trackModel.findModifier(instanceId);

            if (modifier == null)
            {
                continue;
            }

            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

            ModifierColumnInvariant.repairInstance(maps, modifier, type);
        }

        this.host.onModified();
    }

    void onKeyMoved(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (!isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
        float diff = destTick - sourceTick;

        if (ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            Set<String> selectedDopeParams = this.selectedDopeParamIdsAt(instanceId, sourceTick);
            Set<String> selectedChannelPaths = this.selectedModifierChannelPathsAt(instanceId, sourceTick);

            ModifierKeyframeColumnSync.moveDopeParamsExcept(
                maps, instanceId, type, sourceTick, diff, selectedDopeParams
            );
            ModifierKeyframeCompanionMove.moveByExcept(
                maps, instanceId, sourceTick, diff, selectedChannelPaths
            );
        }

        this.view.setStickyAnimatable(instanceId, destTick);
    }

    void onKeyMovedCommitted(UIKeyframeSheet sheet, float sourceTick, float destTick, boolean dirty)
    {
        if (!isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (!ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
        {
            String previous = instanceId + "@" + sourceTick;

            if (this.dragSeededParents.remove(previous))
            {
                ModifierKeyframeColumnSync.removeChildlessParentAt(maps, instanceId, type, sourceTick);
            }

            if (ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, destTick))
            {
                this.dragSeededParents.add(instanceId + "@" + destTick);
            }
        }

        if (dirty)
        {
            Keyframe keep = null;

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - destTick) <= 1.0E-4F)
                {
                    keep = keyframe;
                    break;
                }
            }

            coalesceModifierSelectionAt(sheet, maps, instanceId, type, paramId, destTick, keep);
            sheet.rebindSelection(keep == null ? List.of() : List.of(keep));
        }

        this.view.setStickyAnimatable(instanceId, destTick);
        this.host.onModified();
    }

    void finalizeColumnMerges()
    {
        this.dragSeededParents.clear();

        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps == null || this.view.keyframeEditor == null || this.view.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (!sheet.selection.hasAny() || !isModifierDopeSheet(sheet))
            {
                continue;
            }

            String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
            Modifier modifier = this.trackModel.findModifier(instanceId);

            if (modifier == null)
            {
                continue;
            }

            IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());
            List<Keyframe> selected = new ArrayList<>(sheet.selection.getSelected());
            List<Keyframe> kept = new ArrayList<>();

            for (Keyframe keyframe : selected)
            {
                if (keyframe == null)
                {
                    continue;
                }

                Keyframe keep = coalesceModifierSelectionAt(
                    sheet, maps, instanceId, type, paramId, keyframe.getTick(), keyframe
                );

                if (keep != null)
                {
                    kept.add(keep);
                }
            }

            sheet.rebindSelection(kept);
        }
    }

    void onKeyRemoved(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (!isModifierDopeSheet(sheet))
        {
            return;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || instanceId.isEmpty() || modifier == null)
        {
            return;
        }

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        if (ModifierKeyframeColumnSync.isPackageParam(paramId))
        {
            ModifierKeyframeColumnSync.removeChildrenWithParent(maps, instanceId, type, sourceTick);
            ModifierKeyframeCompanionRemove.removeAt(maps, instanceId, sourceTick);
        }

        this.host.onModified();
    }

    void onKeyInserted(UIKeyframeSheet sheet, float sourceTick, float destTick)
    {
        if (sheet == null || sheet.id == null)
        {
            return;
        }

        float tick = destTick;
        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();

        if (maps != null && maps.hasExpression(sheet.id))
        {
            this.view.getContext().notifyInfo(UIKeys.FILM_VARIABLES_KEY_IGNORED);
        }

        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (ModifierKeyframePaths.isReplayPath(sheet.id))
        {
            ModifierReplayCompanionWeights.applyInsertDefaultIfNeeded(sheet.channel, destTick);
            this.ensureParentForCompanionInsert(maps, modifier, instanceId, tick);
            this.host.onModified();

            return;
        }

        if (ModifierKeyframePaths.isMaskPath(sheet.id)
            || ModifierKeyframePaths.isScopePath(sheet.id)
            || ModifierKeyframePaths.isTargetPath(sheet.id)
            || ModifierKeyframePaths.isFloatCompanionPath(sheet.id))
        {
            this.ensureParentForCompanionInsert(maps, modifier, instanceId, tick);
            this.host.onModified();

            return;
        }

        if (ModifierKeyframePaths.isOverlayTrackPath(sheet.id))
        {
            this.host.onModified();

            return;
        }

        if (!isModifierDopeSheet(sheet))
        {
            return;
        }

        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (maps == null || modifier == null)
        {
            return;
        }

        this.view.setStickyAnimatable(instanceId, tick);

        IModifierType type = ModifierRegistry.INSTANCE.get(modifier.getType());

        ModifierColumnInvariant.afterParamWrite(
            maps, modifier, type, paramId, tick, this.host.getKeyframeContext()
        );
        ModifierScopeChannelSeeder.pinExclusiveScopeAtTick(
            maps, instanceId, modifier.targetFilter, type, this.host.getKeyframeContext(), tick
        );
        this.host.onModified();
    }

    double resolveAnimatableTick(Modifier modifier)
    {
        if (modifier == null)
        {
            return this.view.keyframeEditor.view.getTick();
        }

        String wantId = modifier.instanceId.get();

        if (this.view.keyframeEditor.editor != null)
        {
            double tick = this.tickIfModifierKeyframe(this.view.keyframeEditor.editor.getKeyframe(), wantId);

            if (!Double.isNaN(tick))
            {
                return tick;
            }
        }

        if (this.view.keyframeEditor.view.getGraph() != null)
        {
            double tick = this.tickIfModifierKeyframe(this.view.keyframeEditor.view.getGraph().getSelected(), wantId);

            if (!Double.isNaN(tick))
            {
                return tick;
            }
        }

        double sticky = this.view.getStickyAnimatableTick(wantId);

        if (!Double.isNaN(sticky))
        {
            return sticky;
        }

        return this.view.keyframeEditor.view.getTick();
    }

    private double tickIfModifierKeyframe(Keyframe keyframe, String wantInstanceId)
    {
        if (keyframe == null || wantInstanceId == null || wantInstanceId.isEmpty())
        {
            return Double.NaN;
        }

        UIKeyframeSheet sheet = this.view.keyframeEditor.getSheet(keyframe);

        if (sheet == null)
        {
            return Double.NaN;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);

        if (!wantInstanceId.equals(instanceId))
        {
            return Double.NaN;
        }

        this.view.setStickyAnimatable(instanceId, keyframe.getTick());

        return keyframe.getTick();
    }

    private void ensureParentForCompanionInsert(
        ModifierKeyframeMaps maps,
        Modifier modifier,
        String instanceId,
        float tick
    )
    {
        if (maps == null || modifier == null || instanceId == null || instanceId.isEmpty())
        {
            return;
        }

        this.view.setStickyAnimatable(instanceId, tick);
        ModifierKeyframeColumnSync.ensureParentAt(maps, instanceId, modifier, tick);
    }

    private Set<String> selectedDopeParamIdsAt(String instanceId, float tick)
    {
        Set<String> out = new HashSet<>();

        if (instanceId == null || instanceId.isEmpty()
            || this.view.keyframeEditor.view.getGraph() == null)
        {
            return out;
        }

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)) || !isModifierDopeSheet(sheet))
            {
                continue;
            }

            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (paramId.isEmpty() || ModifierKeyframeColumnSync.isPackageParam(paramId))
            {
                continue;
            }

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= 1.0E-4F)
                {
                    out.add(paramId);
                    break;
                }
            }
        }

        return out;
    }

    private Set<String> selectedModifierChannelPathsAt(String instanceId, float tick)
    {
        Set<String> out = new HashSet<>();

        if (instanceId == null || instanceId.isEmpty()
            || this.view.keyframeEditor.view.getGraph() == null)
        {
            return out;
        }

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || sheet.channel == null || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)))
            {
                continue;
            }

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= 1.0E-4F)
                {
                    out.add(sheet.id);
                    break;
                }
            }
        }

        return out;
    }

    private static Keyframe coalesceModifierSelectionAt(
        UIKeyframeSheet sheet,
        ModifierKeyframeMaps maps,
        String instanceId,
        IModifierType type,
        String paramId,
        float destTick,
        Keyframe keep
    )
    {
        if (ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
        {
            Keyframe packageKeep = ModifierKeyframeColumnSync.isPackageParam(paramId) ? keep : null;

            ModifierKeyframeColumnSync.coalesceColumnAt(maps, instanceId, type, destTick, packageKeep);

            String prefix = ModifierKeyframePaths.bankPrefix(instanceId, maps.getActiveBank(instanceId));

            maps.forEachPath(path ->
            {
                if (path == null || !path.startsWith(prefix))
                {
                    return;
                }

                if (ModifierKeyframePaths.isScopePath(path)
                    || ModifierKeyframePaths.isMaskPath(path)
                    || ModifierKeyframePaths.isTargetPath(path))
                {
                    ModifierKeyframeColumnSync.coalesceKeep(maps.get(path), destTick, null);
                }
            });
        }
        else
        {
            ModifierKeyframeColumnSync.coalesceKeep(sheet.channel, destTick, keep);
        }

        return keep;
    }

    static boolean isModifierDopeSheet(UIKeyframeSheet sheet)
    {
        if (sheet == null || sheet.id == null)
        {
            return false;
        }

        String instanceId = ModifierKeyframePaths.extractInstanceId(sheet.id);
        String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

        if (instanceId.isEmpty() || paramId.isEmpty())
        {
            return false;
        }

        return !ModifierKeyframePaths.isMaskPath(sheet.id)
            && !ModifierKeyframePaths.isScopePath(sheet.id)
            && !ModifierKeyframePaths.isTargetPath(sheet.id)
            && !ModifierKeyframePaths.isReplayPath(sheet.id)
            && !ModifierKeyframePaths.isOverlayTrackPath(sheet.id)
            && !ModifierKeyframePaths.isFloatCompanionPath(sheet.id);
    }
}

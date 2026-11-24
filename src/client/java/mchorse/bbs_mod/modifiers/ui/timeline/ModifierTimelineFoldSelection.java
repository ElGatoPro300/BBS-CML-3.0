package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.modifiers.ModifiersConstants;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeColumnSync;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframeMaps;
import mchorse.bbs_mod.modifiers.keyframes.ModifierKeyframePaths;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;

/**
 * Captures and restores dope-sheet keyframe selection across sheet rebuilds
 * and modifier-group fold/unfold toggles for {@link UIModifiersTimelineView}.
 */
final class ModifierTimelineFoldSelection
{
    private static final float BANK_TOGGLE_TICK_EPSILON = 1.0E-4F;

    private final UIModifiersTimelineView view;
    private final ModifierTimelineHost host;
    private final ModifierTrackListModel trackModel;
    private SelectionRestore preferredFoldSelection;

    ModifierTimelineFoldSelection(
        UIModifiersTimelineView view,
        ModifierTimelineHost host,
        ModifierTrackListModel trackModel
    )
    {
        this.view = view;
        this.host = host;
        this.trackModel = trackModel;
    }

    void clearPreferredFold()
    {
        this.preferredFoldSelection = null;
    }

    SelectionRestore captureForSheetRebuild(boolean skipStickyReselect, boolean boundInspectorMounted, String stickyInstanceId, double stickyTick)
    {
        Keyframe selected = null;

        if (this.view.keyframeEditor.view.getGraph() != null)
        {
            selected = this.view.keyframeEditor.view.getGraph().getSelected();
        }

        if (selected == null && this.view.keyframeEditor.editor != null)
        {
            selected = this.view.keyframeEditor.editor.getKeyframe();
        }

        if (selected != null)
        {
            UIKeyframeSheet sheet = this.view.keyframeEditor.getSheet(selected);
            String instanceId = sheet == null
                ? ""
                : ModifierKeyframePaths.extractInstanceId(sheet.id);

            if (!instanceId.isEmpty())
            {
                return new SelectionRestore(
                    instanceId,
                    sheet.id == null ? "" : sheet.id,
                    selected.getTick()
                );
            }
        }

        if (!skipStickyReselect
            && boundInspectorMounted
            && stickyInstanceId != null
            && !stickyInstanceId.isEmpty()
            && !Double.isNaN(stickyTick))
        {
            return new SelectionRestore(stickyInstanceId, "", (float) stickyTick);
        }

        return null;
    }

    void reselectAfterFingerprintRebuild(SelectionRestore restore)
    {
        if (restore == null || restore.instanceId == null || restore.instanceId.isEmpty()
            || this.view.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        if (restore.sheetId != null && !restore.sheetId.isEmpty())
        {
            UIKeyframeSheet sheet = this.view.keyframeEditor.view.getDopeSheet().getSheet(restore.sheetId);

            if (sheet != null && sheet.channel != null)
            {
                Keyframe keyframe = findKeyframeAtTick(sheet.channel, restore.tick);

                if (keyframe != null)
                {
                    this.view.keyframeEditor.view.getGraph().clearSelection();
                    sheet.selection.add(keyframe);
                    this.view.keyframeEditor.view.pickKeyframe(keyframe);

                    return;
                }
            }
        }

        this.reselectColumnAnchor(restore.instanceId, restore.tick);
    }

    void onGroupCollapsed(UIKeyframeGroup group)
    {
        if (BBSSettings.editorLayoutSettings == null || group == null)
        {
            return;
        }

        if (group instanceof ModifierTrackGroup modifierGroup)
        {
            boolean expanding = !group.collapsed;
            SelectionRestore beforeFold = this.captureExplicitKeyframeSelection(modifierGroup);

            if (!expanding)
            {
                this.preferredFoldSelection = beforeFold;
            }

            BBSSettings.editorLayoutSettings.setModifierTrackFolded(
                ModifiersConstants.modifierTrackFoldKey(modifierGroup.instanceId),
                group.collapsed
            );
            this.view.forceResync();
            this.clearDopeSelection();

            SelectionRestore toRestore = this.resolveFoldSelectionToRestore(expanding, beforeFold);

            if (toRestore != null)
            {
                this.reselectAfterFold(toRestore, modifierGroup.instanceId, !expanding);
            }

            return;
        }

        if (group instanceof ModifierCompanionTrackGroup companion)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(companion.foldKey(), group.collapsed);
        }
        else if (group instanceof ModifierRegionGroup region)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(region.foldKey(), group.collapsed);
        }
        else if (group instanceof ModifierFolderHeader folder)
        {
            BBSSettings.editorLayoutSettings.setModifierTrackFolded(folder.foldKey(), group.collapsed);
        }
    }

    private void reselectColumnAnchor(String instanceId, float tick)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null || this.view.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        UIKeyframeSheet sheet = this.findColumnAnchorSheet(instanceId);

        if (sheet == null || sheet.channel == null)
        {
            return;
        }

        Keyframe keyframe = findKeyframeAtTick(sheet.channel, tick);

        if (keyframe == null)
        {
            return;
        }

        this.view.keyframeEditor.view.getGraph().clearSelection();
        sheet.selection.add(keyframe);
        this.view.keyframeEditor.view.pickKeyframe(keyframe);
    }

    private UIKeyframeSheet findColumnAnchorSheet(String instanceId)
    {
        if (this.view.keyframeEditor.view.getGraph() == null)
        {
            return null;
        }

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null)
            {
                continue;
            }

            String sheetInstance = ModifierKeyframePaths.extractInstanceId(sheet.id);
            String paramId = ModifierKeyframePaths.extractParamId(sheet.id);

            if (instanceId.equals(sheetInstance) && ModifierKeyframeColumnSync.isColumnAnchorParam(paramId))
            {
                return sheet;
            }
        }

        return null;
    }

    private static Keyframe findKeyframeAtTick(KeyframeChannel<?> channel, float tick)
    {
        if (channel == null || channel.isEmpty())
        {
            return null;
        }

        for (Keyframe keyframe : channel.getKeyframes())
        {
            if (keyframe != null && Math.abs(keyframe.getTick() - tick) <= BANK_TOGGLE_TICK_EPSILON)
            {
                return keyframe;
            }
        }

        return null;
    }

    private SelectionRestore resolveFoldSelectionToRestore(boolean expanding, SelectionRestore beforeFold)
    {
        if (!expanding)
        {
            return beforeFold;
        }

        SelectionRestore preferred = this.preferredFoldSelection;

        this.preferredFoldSelection = null;

        if (preferred == null)
        {
            return beforeFold;
        }

        if (beforeFold == null)
        {
            return preferred;
        }

        return mergeFoldSelections(preferred, beforeFold);
    }

    private static SelectionRestore mergeFoldSelections(SelectionRestore preferred, SelectionRestore liveCollapsed)
    {
        if (preferred == null)
        {
            return liveCollapsed;
        }

        if (liveCollapsed == null)
        {
            return preferred;
        }

        List<SheetSelection> sheets = new ArrayList<>();
        boolean packageRow = false;

        for (SheetSelection entry : preferred.sheets)
        {
            if (entry != null && !entry.packageSheet)
            {
                sheets.add(entry);
            }
        }

        SelectionRestore packageSource = liveCollapsed.packageRow ? liveCollapsed : preferred;

        for (SheetSelection entry : packageSource.sheets)
        {
            if (entry != null && entry.packageSheet)
            {
                sheets.add(entry);
                packageRow = true;
            }
        }

        if (sheets.isEmpty())
        {
            return liveCollapsed;
        }

        return new SelectionRestore(preferred.instanceId, sheets, packageRow);
    }

    private SelectionRestore captureExplicitKeyframeSelection(ModifierTrackGroup group)
    {
        if (group == null || group.instanceId == null || group.instanceId.isEmpty()
            || this.view.keyframeEditor.view.getGraph() == null)
        {
            return null;
        }

        String packageSheetId = group.packageSheet == null || group.packageSheet.id == null
            ? ""
            : group.packageSheet.id;
        List<SheetSelection> sheets = new ArrayList<>();
        boolean packageRow = false;

        for (UIKeyframeSheet sheet : this.view.keyframeEditor.view.getGraph().getSheets())
        {
            if (sheet == null || sheet.id == null || sheet.channel == null || !sheet.selection.hasAny())
            {
                continue;
            }

            if (!group.instanceId.equals(ModifierKeyframePaths.extractInstanceId(sheet.id)))
            {
                continue;
            }

            List<Float> ticks = new ArrayList<>();

            for (Keyframe keyframe : sheet.selection.getSelected())
            {
                if (keyframe != null)
                {
                    ticks.add(keyframe.getTick());
                }
            }

            if (ticks.isEmpty())
            {
                continue;
            }

            boolean isPackageRow = !packageSheetId.isEmpty() && sheet.id.equals(packageSheetId);

            if (isPackageRow)
            {
                packageRow = true;
            }

            sheets.add(new SheetSelection(sheet.id, ticks, isPackageRow));
        }

        if (sheets.isEmpty())
        {
            return null;
        }

        return new SelectionRestore(group.instanceId, sheets, packageRow);
    }

    private void clearDopeSelection()
    {
        if (this.view.keyframeEditor.view.getGraph() != null)
        {
            this.view.keyframeEditor.view.getGraph().clearSelection();
        }
        else
        {
            this.view.dismissEditPanel();
        }
    }

    private void reselectAfterFold(SelectionRestore restore, String instanceId, boolean collapsing)
    {
        if (restore == null || restore.sheets == null || restore.sheets.isEmpty()
            || this.view.keyframeEditor.view.getGraph() == null)
        {
            return;
        }

        this.view.keyframeEditor.view.getGraph().clearSelection();

        Keyframe pick = null;
        boolean restoredAny = false;
        UIKeyframeSheet packageSheet = this.findPackageSheetForInstance(instanceId);

        for (SheetSelection entry : restore.sheets)
        {
            UIKeyframeSheet sheet = this.resolveFoldRestoreSheet(entry, instanceId);

            if (sheet == null || sheet.channel == null)
            {
                continue;
            }

            if (collapsing && !entry.packageSheet && sheet == packageSheet)
            {
                continue;
            }

            for (float tick : entry.ticks)
            {
                Keyframe keyframe = findKeyframeAtTick(sheet.channel, tick);

                if (keyframe == null)
                {
                    continue;
                }

                sheet.selection.add(keyframe);
                restoredAny = true;

                if (pick == null)
                {
                    pick = keyframe;
                }
            }
        }

        if (restoredAny && pick != null)
        {
            this.view.keyframeEditor.view.pickKeyframe(pick);
        }
    }

    private UIKeyframeSheet resolveFoldRestoreSheet(SheetSelection entry, String instanceId)
    {
        if (entry == null)
        {
            return null;
        }

        if (entry.packageSheet)
        {
            return this.findColumnAnchorSheetForInstance(instanceId);
        }

        if (entry.sheetId == null || entry.sheetId.isEmpty())
        {
            return null;
        }

        return this.view.keyframeEditor.view.getDopeSheet().getSheet(entry.sheetId);
    }

    private UIKeyframeSheet findPackageSheetForInstance(String instanceId)
    {
        if (instanceId == null || instanceId.isEmpty()
            || this.view.keyframeEditor.view.getDopeSheet() == null)
        {
            return null;
        }

        return findPackageSheet(this.view.keyframeEditor.view.getDopeSheet().getElements(), instanceId);
    }

    private static UIKeyframeSheet findPackageSheet(List<UIKeyframeElement> elements, String instanceId)
    {
        for (UIKeyframeElement element : elements)
        {
            if (element instanceof ModifierTrackGroup group && instanceId.equals(group.instanceId))
            {
                return group.packageSheet;
            }

            if (element instanceof UIKeyframeGroup container && !(element instanceof ModifierTrackGroup))
            {
                UIKeyframeSheet nested = findPackageSheet(container.children, instanceId);

                if (nested != null)
                {
                    return nested;
                }
            }
        }

        return null;
    }

    private UIKeyframeSheet findColumnAnchorSheetForInstance(String instanceId)
    {
        ModifierKeyframeMaps maps = this.host.getModifierKeyframes();
        Modifier modifier = this.trackModel.findModifier(instanceId);

        if (maps == null || modifier == null)
        {
            return null;
        }

        return this.findColumnAnchorSheet(instanceId);
    }

    static final class SelectionRestore
    {
        final String instanceId;
        final String sheetId;
        final float tick;
        final List<SheetSelection> sheets;
        final boolean packageRow;

        SelectionRestore(String instanceId, String sheetId, float tick)
        {
            this(instanceId, sheetId, tick, false);
        }

        SelectionRestore(String instanceId, String sheetId, float tick, boolean packageRow)
        {
            this.instanceId = instanceId;
            this.sheetId = sheetId == null ? "" : sheetId;
            this.tick = tick;
            this.packageRow = packageRow;
            this.sheets = this.sheetId.isEmpty()
                ? List.of()
                : List.of(new SheetSelection(this.sheetId, List.of(tick), packageRow));
        }

        SelectionRestore(String instanceId, List<SheetSelection> sheets, boolean packageRow)
        {
            this.instanceId = instanceId;
            this.sheets = sheets == null ? List.of() : List.copyOf(sheets);
            this.packageRow = packageRow;

            SheetSelection first = this.sheets.isEmpty() ? null : this.sheets.get(0);

            this.sheetId = first == null ? "" : first.sheetId;
            this.tick = first == null || first.ticks.isEmpty() ? 0F : first.ticks.get(0);
        }
    }

    static final class SheetSelection
    {
        final String sheetId;
        final List<Float> ticks;
        final boolean packageSheet;

        SheetSelection(String sheetId, List<Float> ticks, boolean packageSheet)
        {
            this.sheetId = sheetId == null ? "" : sheetId;
            this.ticks = ticks == null ? List.of() : List.copyOf(ticks);
            this.packageSheet = packageSheet;
        }
    }
}

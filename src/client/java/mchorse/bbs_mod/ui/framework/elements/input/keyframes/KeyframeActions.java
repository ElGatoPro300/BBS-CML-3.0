package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UIKeyframeDopeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.UITransformKeyframeGraph;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.List;
import java.util.Map;

/**
 * What can be done to the keyframes of an editor without pointing at them, shared by its key bindings and the timeline
 * toolbar. Actions that depend on a position use the playhead.
 */
public class KeyframeActions
{
    private final UIKeyframes keyframes;
    private final KeyframesOperations operations;
    private final UICopyPasteController copyPaste;

    KeyframeActions(UIKeyframes keyframes, KeyframesOperations operations, UICopyPasteController copyPaste)
    {
        this.keyframes = keyframes;
        this.operations = operations;
        this.copyPaste = copyPaste;
    }

    /* State */

    /** Keyframes can't be touched while a gesture that moves them is going on. */
    public boolean canModify()
    {
        return !this.operations.isScaling() && !this.operations.isStacking();
    }

    public boolean hasSelection()
    {
        return this.canModify() && this.keyframes.getGraph().getSelected() != null;
    }

    /** Whether some track has two or more keyframes selected. */
    public boolean canSpread()
    {
        return this.canModify() && this.keyframes.getGraph().getSheets().stream()
            .anyMatch((sheet) -> sheet.selection.getSelected().size() >= 2);
    }

    public boolean canAdjustValues()
    {
        return this.canModify() && this.keyframes.getGraph().getSheets().stream()
            .anyMatch((sheet) -> sheet.selection.getSelected().size() >= 2 && KeyframeFactories.isNumeric(sheet.channel.getFactory()));
    }

    public boolean isEditingTrack()
    {
        return this.keyframes.isEditing();
    }

    /* Clipboard */

    public void copy()
    {
        if (this.copyPaste.copy())
        {
            UIUtils.playClick();
        }
    }

    public void cut()
    {
        if (this.copyPaste.cut(this::remove))
        {
            UIUtils.playClick();
        }
    }

    public void remove()
    {
        this.keyframes.getGraph().removeSelected();
    }

    /** Opens the presets, which paste at the playhead. */
    public void openPresets()
    {
        if (this.copyPaste.canPreviewPresets())
        {
            this.copyPaste.openPresets(this.keyframes.getContext(), this.getPlayheadX(), this.keyframes.area.my());
            UIUtils.playClick();
        }
    }

    /* Selection */

    public void selectAll()
    {
        this.keyframes.getGraph().selectAll();
    }

    /** Selects what is before (-1) or after (1) the playhead. */
    public void selectSide(int direction)
    {
        this.keyframes.getGraph().selectAfter(this.keyframes.getTick(), direction);
    }

    public void selectColumn()
    {
        this.keyframes.getGraph().selectByX(this.getPlayheadX());
    }

    public void selectNeighbor(int direction)
    {
        this.keyframes.selectNextKeyframe(direction);
    }

    /** The keyframe of a track before (-1) or after (1) a tick, or null. */
    public Keyframe findNeighbor(UIKeyframeSheet sheet, float tick, int direction)
    {
        return this.operations.findNeighbor(sheet, tick, direction);
    }

    public void selectOnly(Keyframe keyframe)
    {
        this.keyframes.getGraph().clearSelection();
        this.keyframes.getGraph().selectKeyframe(keyframe);
    }

    /** Selects the keyframes that hold the value of the one at the point, if there is one there. */
    public void selectSame(int mouseX, int mouseY, boolean trackOnly, boolean add)
    {
        this.operations.selectSame(mouseX, mouseY, trackOnly, add);
    }

    /* Track editing */

    /** Only numbers and transforms have a graph of their own. */
    public boolean canEditTrack(UIKeyframeSheet sheet)
    {
        return !this.keyframes.isSingle() && sheet != null
            && (KeyframeFactories.isNumeric(sheet.channel.getFactory()) || UITransformKeyframeGraph.supports(sheet));
    }

    /** Whether there is more than one track, so picking one to edit makes sense. */
    public boolean canPickTrackToEdit()
    {
        return this.canPlace() && !this.keyframes.isSingle();
    }

    /** With a selection it works anywhere; without one a track has to be picked. */
    public boolean canSelectNeighbor()
    {
        return this.canPlace() || this.hasSelection();
    }

    public void editTrack(UIKeyframeSheet sheet)
    {
        this.keyframes.editSheet(sheet);
    }

    /* Gestures started from outside the timeline, which show a hint of what to do */

    /** Scaling needs keyframes at two different ticks at least. */
    public boolean canScaleTime()
    {
        return this.hasSelection() && this.operations.getSelectionLength() > 0F;
    }

    public void scaleTime()
    {
        this.operations.scaleTimeWithHint();
    }

    public void stack()
    {
        this.operations.stackWithHint();
    }

    /* Edition */

    public void viewAll()
    {
        this.keyframes.resetView();
    }

    public void round()
    {
        this.operations.roundKeyframes();
    }

    public void spread()
    {
        this.operations.spreadKeyframes();
    }

    /** Applies to the selection the difference of its first two keyframes, or of its last two. */
    public void adjustValues(boolean last)
    {
        this.operations.adjustValues(last);
    }

    public void setInterpolation(IInterp interp)
    {
        Keyframe selected = this.keyframes.getGraph().getSelected();

        if (selected == null)
        {
            return;
        }

        Interpolation interpolation = new Interpolation("interp", selected.getInterpolation().getMap());

        interpolation.copy(selected.getInterpolation());
        interpolation.setInterp(interp);
        this.keyframes.getGraph().setInterpolation(interpolation);
        this.keyframes.triggerChange();
    }

    /** Opens the interpolation menu of the picked keyframe, which lives in its properties. */
    public void openInterpolation()
    {
        for (UIElement parent = this.keyframes.getParent(); parent != null; parent = parent.getParent())
        {
            if (parent instanceof UIKeyframeEditor editor && editor.editor != null)
            {
                editor.editor.interp.clickItself();

                return;
            }
        }
    }

    public void exitTrack()
    {
        this.keyframes.editSheet(null);
    }

    /* What the modes of the timeline need */

    /** Keyframes can only be placed on the rows of the tracks, not on the graph of one. */
    public boolean canPlace()
    {
        return this.canModify() && !this.keyframes.isEditing();
    }

    public boolean canPaste()
    {
        return this.canPlace() && this.copyPaste.canPaste();
    }

    /** A copy of the selected keyframes, by track. */
    public Map<String, UIKeyframes.PastedKeyframes> getSelection()
    {
        return UIKeyframes.parseKeyframes(this.copyPaste.getSupplier().get());
    }

    public Map<String, UIKeyframes.PastedKeyframes> getClipboard()
    {
        return UIKeyframes.parseKeyframes(Window.getClipboardMap(this.copyPaste.copyPrefix));
    }

    public UIKeyframeSheet getSheetAt(int mouseY)
    {
        return this.keyframes.getGraph().getSheet(mouseY);
    }

    /** The track and tick each keyframe of a copy would take, if it were placed there. */
    public List<Pair<UIKeyframeSheet, Float>> getPlacement(Map<String, UIKeyframes.PastedKeyframes> copy, float tick, int mouseY)
    {
        return KeyframesClipboard.getPlacement(this.keyframes.getGraph(), copy, tick, mouseY);
    }

    public void place(Map<String, UIKeyframes.PastedKeyframes> copy, float tick, int mouseY)
    {
        this.keyframes.pasteKeyframes(copy, tick, mouseY);
    }

    public void insert(UIKeyframeSheet sheet, float tick)
    {
        this.keyframes.getGraph().addKeyframe(sheet, tick, null);
    }

    public void renderPreview(UIContext context, UIKeyframeSheet sheet, float tick, int color)
    {
        UIKeyframeDopeSheet dopeSheet = this.keyframes.getDopeSheet();

        if (dopeSheet.isRowVisible(sheet))
        {
            dopeSheet.renderPreviewKeyframe(context, sheet, tick, color);
        }
    }

    private int getPlayheadX()
    {
        return this.keyframes.toGraphX(this.keyframes.getTick());
    }
}

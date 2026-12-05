package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.ui.utils.presets.UICopyPasteController;
import mchorse.bbs_mod.utils.interps.IInterp;
import mchorse.bbs_mod.utils.interps.Interpolation;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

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

    private int getPlayheadX()
    {
        return this.keyframes.toGraphX(this.keyframes.getTick());
    }
}

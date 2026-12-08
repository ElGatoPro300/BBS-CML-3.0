package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.IUIKeyframeGraph;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.graphs.KeyframeType;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;

/**
 * Handles mouse clicks, drags, box-selection, scrolling, and Escape cancellation
 * for {@link UIKeyframes}.
 */
final class KeyframesInputController
{
    private final UIKeyframes keyframes;
    private final KeyframesOperations operations;
    private final KeyframesClipboard clipboard;

    private boolean selecting;
    private boolean navigating;
    private int dragging = -1;
    private Pair<Keyframe, KeyframeType> draggingData;

    private int lastX;
    private int lastY;
    private int originalX;
    private int originalY;
    private float originalT;
    private Object originalV;

    KeyframesInputController(UIKeyframes keyframes, KeyframesOperations operations, KeyframesClipboard clipboard)
    {
        this.keyframes = keyframes;
        this.operations = operations;
        this.clipboard = clipboard;
    }

    boolean isSelecting()
    {
        return this.selecting;
    }

    boolean isNavigating()
    {
        return this.navigating;
    }

    int getOriginalX()
    {
        return this.originalX;
    }

    int getOriginalY()
    {
        return this.originalY;
    }

    void setOrigin(int x, int y)
    {
        this.originalX = x;
        this.originalY = y;
    }

    Area getGrabbingArea(UIContext context, boolean hasTimelineChrome)
    {
        Area area = new Area();

        area.setPoints(this.originalX, this.originalY, context.mouseX, context.mouseY, 3);

        if (hasTimelineChrome)
        {
            this.keyframes.contentArea.clamp(area);
        }

        return area;
    }

    Boolean handleMouseClicked(UIContext context)
    {
        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();

        if (!this.keyframes.contentArea.isInside(context))
        {
            return null;
        }

        if (currentGraph.mouseClicked(context))
        {
            return true;
        }

        if (this.operations.isScaling())
        {
            /* A right click gives up on a scaling started from outside, whose hint says so */
            this.operations.finishScaling(context.mouseButton == 1 && this.operations.isHinted());

            return true;
        }

        if (this.operations.isStacking())
        {
            this.operations.stackKeyframes(context.mouseButton == 1);

            return true;
        }

        if (this.keyframes.graphArea.isInside(context))
        {
            if (this.keyframes.getInteractions().click(context))
            {
                return true;
            }

            this.lastX = this.originalX = context.mouseX;
            this.lastY = this.originalY = context.mouseY;

            if (context.mouseButton == 1 && this.keyframes.isTrackPickActive())
            {
                this.keyframes.cancelTrackPick();

                return true;
            }

            if (context.mouseButton == 0
                && this.keyframes.tryTrackPick(currentGraph.getSheet(context.mouseY)))
            {
                return true;
            }

            if (Window.isCtrlPressed() && context.mouseButton == 0)
            {
                this.removeOrCreateKeyframe(context);
            }
            else if (Window.isAltPressed() && context.mouseButton == 0)
            {
                this.duplicateOrSelectColumn(context);
            }
            else if (context.mouseButton == 0)
            {
                this.pickOrStartSelectingKeyframes(context);
            }
            else if (context.mouseButton == 2)
            {
                this.navigating = true;
            }

            return context.mouseButton != 1;
        }

        return null;
    }

    void handleMouseReleased(UIContext context)
    {
        IKeyframeTrackHeaderChrome chrome = this.keyframes.getTrackHeaderChrome();

        if (chrome != null && chrome.isDragging())
        {
            chrome.onEndDrag();
        }

        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();

        currentGraph.mouseReleased(context);

        if (this.selecting)
        {
            currentGraph.selectInArea(this.keyframes.getGrabbingArea(context));
        }

        if (this.dragging > 0)
        {
            this.keyframes.submitKeyframes();
            currentGraph.pickSelected();
        }

        this.navigating = false;
        this.selecting = false;
        this.dragging = -1;
    }

    boolean handleMouseScrolled(UIContext context)
    {
        if (this.keyframes.area.isInside(context) && this.operations.isStacking())
        {
            this.operations.adjustStackOffset(context.mouseWheel);

            return true;
        }

        if (this.keyframes.area.isInside(context) && !this.navigating && !this.operations.isScaling())
        {
            this.keyframes.getGraph().mouseScrolled(context);

            return true;
        }

        return false;
    }

    boolean handleKeyPressed(UIContext context)
    {
        if (this.keyframes.getInteractions().keyPressed(context))
        {
            return true;
        }

        if (this.keyframes.isTrackPickActive() && context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.keyframes.cancelTrackPick();

            return true;
        }

        if (this.keyframes.isEditing() && context.isPressed(InputCodes.KEY_ESCAPE) && !this.keyframes.isSingle())
        {
            this.keyframes.editSheet(null);

            return true;
        }

        if ((this.operations.isScaling() || this.operations.isStacking()) && context.isPressed(InputCodes.KEY_ESCAPE))
        {
            if (this.operations.isScaling())
            {
                this.operations.finishScaling(true);
            }

            if (this.operations.isStacking())
            {
                this.operations.stackKeyframes(true);
            }

            return true;
        }

        return false;
    }

    void handleMouse(UIContext context)
    {
        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();

        currentGraph.handleMouse(context, this.lastX, this.lastY);

        int mouseX = context.mouseX;
        int mouseY = context.mouseY;
        boolean mouseHasMoved = Math.abs(mouseX - this.originalX) > 2 || Math.abs(mouseY - this.originalY) > 2;

        if (this.operations.isScaling())
        {
            this.operations.updateScaling(context, this.originalX);
        }
        else if (this.dragging == 0 && mouseHasMoved)
        {
            this.dragging = 1;
        }
        else if (this.dragging == 1)
        {
            if (currentGraph.getSelected() != null)
            {
                currentGraph.dragKeyframes(context, this.draggingData, this.originalX, this.originalY, this.originalT, this.originalV);
            }
            else
            {
                this.keyframes.moveNoKeyframes(context);
            }
        }

        this.lastX = mouseX;
        this.lastY = mouseY;
    }

    private void removeOrCreateKeyframe(UIContext context)
    {
        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();
        Pair<Keyframe, KeyframeType> keyframe = currentGraph.findKeyframe(context.mouseX, context.mouseY);

        if (keyframe != null)
        {
            currentGraph.removeKeyframe(keyframe.a);
        }
        else
        {
            currentGraph.addKeyframe(context.mouseX, context.mouseY);
        }
    }

    private void duplicateOrSelectColumn(UIContext context)
    {
        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();

        if (currentGraph.getSelected() != null && !Window.isShiftPressed())
        {
            int tick = (int) Math.round(this.keyframes.fromGraphX(context.mouseX));

            this.keyframes.pasteKeyframes(UIKeyframes.parseKeyframes(this.clipboard.serializeKeyframes()), tick, context.mouseY);

            return;
        }

        currentGraph.selectByX(context.mouseX);
    }

    private void pickOrStartSelectingKeyframes(UIContext context)
    {
        IUIKeyframeGraph currentGraph = this.keyframes.getGraph();
        Pair<Keyframe, KeyframeType> pair = currentGraph.findKeyframe(context.mouseX, context.mouseY);
        Keyframe found = pair == null ? null : pair.a;
        boolean shift = Window.isShiftPressed();

        if (shift && found == null)
        {
            this.selecting = true;
        }

        if (found != null)
        {
            UIKeyframeSheet sheet = currentGraph.getSheet(found);

            if (!shift && !sheet.selection.has(found))
            {
                currentGraph.clearSelection();
            }

            sheet.selection.add(found);

            found = currentGraph.getSelected();

            this.keyframes.pickKeyframe(found);
        }
        else if (!this.selecting)
        {
            currentGraph.clearSelection();
            this.keyframes.pickKeyframe(null);
        }

        if (!this.selecting)
        {
            this.dragging = 0;
            this.draggingData = pair;

            if (pair != null && pair.b != KeyframeType.REGULAR)
            {
                found = pair.a;
            }

            this.keyframes.cacheKeyframes();

            if (found != null)
            {
                this.originalT = found.getTick();
                this.originalV = found.getFactory().copy(found.getValue());
            }
        }
    }
}

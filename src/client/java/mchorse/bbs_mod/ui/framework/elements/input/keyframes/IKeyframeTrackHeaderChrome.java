package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Optional left-strip chrome (drag / expand) for specialized timelines.
 * Null on {@link UIKeyframes} means default dope-sheet behavior only.
 */
public interface IKeyframeTrackHeaderChrome
{
    public boolean applies(UIKeyframeElement element);

    /**
     * Whether the rows of this timeline always show a soft gradient of their colour at the left (the hover one, weaker), not only
     * while the mouse is over them.
     */
    public default boolean tintsRows()
    {
        return false;
    }

    public boolean hasDragHandle(UIKeyframeElement element);

    /**
     * When false, the dope label strip omits the compact/expanded mode icon
     * (fold is owned by the group chevron instead).
     */
    public default boolean hasExpandToggle(UIKeyframeElement element)
    {
        return true;
    }

    public boolean isExpanded(UIKeyframeElement element);

    public Icon dragIcon();

    public Icon expandIcon(boolean expanded);

    public boolean onToggleExpand(UIKeyframeElement element);

    public boolean onBeginDrag(UIKeyframeElement element, int mouseY, int listOriginY);

    public void onDragMove(int mouseY, double trackHeight);

    /**
     * Drawn over the whole timeline (label strip and graph) after every row, while a row is dragged: the place it would land.
     *
     * @param area        the area of the timeline
     * @param trackHeight the height of a row
     */
    public default void renderDragOverlay(UIContext context, Area area, double trackHeight)
    {
    }

    /** The drag moved; a chrome that needs the whole mouse (not only y) overrides this one. */
    public default void onDragMove(UIContext context, double trackHeight)
    {
        this.onDragMove(context.mouseY, trackHeight);
    }

    public boolean onEndDrag();

    public boolean isDragging();

    public int dragHighlightIndex();

    public int topLevelIndex(UIKeyframeElement element);

    /** Extra icon buttons after the drag / expand icons (visible on hover), in order. */
    public default int extraButtons(UIKeyframeElement element)
    {
        return 0;
    }

    public default Icon extraButtonIcon(UIKeyframeElement element, int index)
    {
        return null;
    }

    /** Drawn at half strength: the button still works but something above it (a folder) overrides its effect. */
    public default boolean extraButtonDimmed(UIKeyframeElement element, int index)
    {
        return false;
    }

    /** Lit when the state the button toggles is on (e.g. the padlock is closed). */
    public default boolean extraButtonActive(UIKeyframeElement element, int index)
    {
        return false;
    }

    /** @return true if the click was consumed */
    public default boolean onExtraButton(UIKeyframeElement element, int index)
    {
        return false;
    }

    /** Width at the right edge of the label strip that {@link #renderExtras} and the fold arrow draw over, so the title stops before it. */
    public default int trailingWidth(UIKeyframeElement element)
    {
        return 0;
    }

    public default void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
    }

    /**
     * Like {@link #trailingWidth(UIKeyframeElement)} for a row the cursor is on. While it is, the {@link #extraButtons} are drawn at
     * the left, so a chrome should not keep a copy of the same state icons at the right: it returns the room it really uses.
     */
    public default int trailingWidth(UIKeyframeElement element, boolean hover)
    {
        return this.trailingWidth(element);
    }

    /** Like {@link #renderExtras(UIContext, UIKeyframeElement, int, int, int, int)} for a row the cursor may be on (see {@link #trailingWidth(UIKeyframeElement, boolean)}). */
    public default void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th, boolean hover)
    {
        this.renderExtras(context, element, lx, y, w, th);
    }

    /**
     * Label-strip click outside drag/expand icons (e.g. open a side inspector).
     * @return true if the click was consumed
     */
    public default boolean onHeaderSelect(UIKeyframeElement element)
    {
        return false;
    }
}

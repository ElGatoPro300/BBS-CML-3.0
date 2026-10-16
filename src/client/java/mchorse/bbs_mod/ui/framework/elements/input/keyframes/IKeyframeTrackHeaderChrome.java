package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.icons.Icon;

/**
 * Optional left-strip chrome (drag / expand) for specialized timelines.
 * Null on {@link UIKeyframes} means default dope-sheet behavior only.
 */
public interface IKeyframeTrackHeaderChrome
{
    public boolean applies(UIKeyframeElement element);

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

    public boolean onEndDrag();

    public boolean isDragging();

    public int dragHighlightIndex();

    public int topLevelIndex(UIKeyframeElement element);

    public default void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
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

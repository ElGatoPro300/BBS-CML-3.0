package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * The drag handle at the left of each variable track, to reorder them as the Modifiers timeline does. The tracks are one flat
 * list of equal rows: dragging a row picks the place under the mouse and the move is made when the mouse is released.
 */
final class VariableTrackHeaderChrome implements IKeyframeTrackHeaderChrome
{
    private final Supplier<List<? extends UIKeyframeElement>> rows;
    private final BiConsumer<Integer, Integer> move;
    private final IntConsumer changeKind;

    private int from = -1;
    private int to = -1;
    private int originY;

    /**
     * @param rows the sheets in list order
     * @param move receives the place a track was dragged from and to
     * @param changeKind receives the place of the track whose type button was clicked
     */
    VariableTrackHeaderChrome(Supplier<List<? extends UIKeyframeElement>> rows, BiConsumer<Integer, Integer> move, IntConsumer changeKind)
    {
        this.rows = rows;
        this.move = move;
        this.changeKind = changeKind;
    }

    @Override
    public boolean applies(UIKeyframeElement element)
    {
        return this.topLevelIndex(element) >= 0;
    }

    @Override
    public boolean hasDragHandle(UIKeyframeElement element)
    {
        return this.rows.get().size() > 1;
    }

    @Override
    public boolean hasExpandToggle(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public boolean isExpanded(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public Icon dragIcon()
    {
        return Icons.ALL_DIRECTIONS;
    }

    @Override
    public Icon expandIcon(boolean expanded)
    {
        return Icons.LIST;
    }

    @Override
    public boolean onToggleExpand(UIKeyframeElement element)
    {
        return false;
    }

    @Override
    public boolean onBeginDrag(UIKeyframeElement element, int mouseY, int listOriginY)
    {
        this.from = this.topLevelIndex(element);
        this.to = this.from;
        this.originY = listOriginY;

        return this.from >= 0;
    }

    @Override
    public void onDragMove(int mouseY, double trackHeight)
    {
        if (this.from < 0 || trackHeight <= 0D)
        {
            return;
        }

        int index = (int) Math.floor((mouseY - this.originY) / trackHeight);

        this.to = Math.max(0, Math.min(this.rows.get().size() - 1, index));
    }

    @Override
    public boolean onEndDrag()
    {
        boolean moved = this.from >= 0 && this.to >= 0 && this.from != this.to;

        if (moved)
        {
            this.move.accept(this.from, this.to);
        }

        this.from = -1;
        this.to = -1;

        return moved;
    }

    /** The button that changes the type of the variable, just right of the drag handle. */
    @Override
    public int extraButtons(UIKeyframeElement element)
    {
        return 1;
    }

    @Override
    public Icon extraButtonIcon(UIKeyframeElement element, int index)
    {
        return Icons.REFRESH;
    }

    @Override
    public boolean onExtraButton(UIKeyframeElement element, int index)
    {
        int row = this.topLevelIndex(element);

        if (row >= 0)
        {
            this.changeKind.accept(row);
        }

        return true;
    }

    @Override
    public boolean isDragging()
    {
        return this.from >= 0;
    }

    @Override
    public int dragHighlightIndex()
    {
        return this.from >= 0 ? this.to : -1;
    }

    @Override
    public int topLevelIndex(UIKeyframeElement element)
    {
        return this.rows.get().indexOf(element);
    }
}

package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * The chrome at the left of the variable rows. A track has a drag handle (to reorder it, or to drop it on another group) and a button
 * to change its type; a group has a drag handle (to put it in another place of the root) and a button for its menu (rename, remove).
 * Dragging picks the row under the mouse, a track or a group, highlights it, and the drop is made when the mouse is released.
 */
final class VariableTrackHeaderChrome implements IKeyframeTrackHeaderChrome
{
    private final Supplier<List<? extends UIKeyframeElement>> rows;
    private final BiConsumer<Integer, UIKeyframeElement> drop;
    private final IntConsumer changeKind;
    private final IntFunction<UIKeyframeElement> elementAt;
    private final Consumer<VariableGroupHeader> groupMenu;
    private final BiConsumer<VariableGroupHeader, UIKeyframeElement> dropGroup;

    private int from = -1;
    private VariableGroupHeader draggedGroup;
    private UIKeyframeElement target;

    /**
     * @param rows       the sheets in list order
     * @param drop       receives the place of the dragged track and the row it was dropped on ({@code null}: on no row)
     * @param changeKind receives the place of the track whose type button was clicked
     * @param elementAt  the row (track or group) under a mouse y, or {@code null}
     * @param groupMenu  opens the menu of a group
     * @param dropGroup  receives a dragged group and the row it was dropped on ({@code null}: on no row)
     */
    VariableTrackHeaderChrome(
        Supplier<List<? extends UIKeyframeElement>> rows,
        BiConsumer<Integer, UIKeyframeElement> drop,
        IntConsumer changeKind,
        IntFunction<UIKeyframeElement> elementAt,
        Consumer<VariableGroupHeader> groupMenu,
        BiConsumer<VariableGroupHeader, UIKeyframeElement> dropGroup
    )
    {
        this.rows = rows;
        this.drop = drop;
        this.changeKind = changeKind;
        this.elementAt = elementAt;
        this.groupMenu = groupMenu;
        this.dropGroup = dropGroup;
    }

    @Override
    public boolean applies(UIKeyframeElement element)
    {
        return element instanceof UIKeyframeGroup || this.topLevelIndex(element) >= 0;
    }

    @Override
    public boolean hasDragHandle(UIKeyframeElement element)
    {
        return this.topLevelIndex(element) >= 0 || element instanceof VariableGroupHeader;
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
        this.draggedGroup = element instanceof VariableGroupHeader header ? header : null;
        this.target = null;

        return this.from >= 0 || this.draggedGroup != null;
    }

    @Override
    public void onDragMove(int mouseY, double trackHeight)
    {
        if (this.isDragging())
        {
            /* The row the mouse is over, asked to the dope sheet's own geometry */
            this.target = this.elementAt.apply(mouseY);
        }
    }

    @Override
    public boolean onEndDrag()
    {
        UIKeyframeElement dragged = this.dragged();
        boolean moved = dragged != null && this.target != dragged;

        if (moved && this.draggedGroup != null)
        {
            this.dropGroup.accept(this.draggedGroup, this.target);
        }
        else if (moved)
        {
            this.drop.accept(this.from, this.target);
        }

        this.from = -1;
        this.draggedGroup = null;
        this.target = null;

        return moved;
    }

    @Override
    public boolean isDragging()
    {
        return this.from >= 0 || this.draggedGroup != null;
    }

    private UIKeyframeElement dragged()
    {
        if (this.draggedGroup != null)
        {
            return this.draggedGroup;
        }

        return this.from >= 0 && this.from < this.rows.get().size() ? this.rows.get().get(this.from) : null;
    }

    @Override
    public int dragHighlightIndex()
    {
        return -1;
    }

    @Override
    public void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th)
    {
        if (this.isDragging() && element == this.target && element != this.dragged())
        {
            context.batcher.box(lx, y, lx + w, y + th, Colors.setA(Colors.ACTIVE, 0.35F));
        }
    }

    /** The button at the left: the type of a track, the menu of a group of the author. */
    @Override
    public int extraButtons(UIKeyframeElement element)
    {
        return this.topLevelIndex(element) >= 0 || element instanceof VariableGroupHeader ? 1 : 0;
    }

    @Override
    public Icon extraButtonIcon(UIKeyframeElement element, int index)
    {
        return element instanceof VariableGroupHeader ? Icons.EDIT : Icons.REFRESH;
    }

    @Override
    public boolean onExtraButton(UIKeyframeElement element, int index)
    {
        if (element instanceof VariableGroupHeader header)
        {
            this.groupMenu.accept(header);

            return true;
        }

        int row = this.topLevelIndex(element);

        if (row >= 0)
        {
            this.changeKind.accept(row);
        }

        return true;
    }

    @Override
    public int topLevelIndex(UIKeyframeElement element)
    {
        return this.rows.get().indexOf(element);
    }
}

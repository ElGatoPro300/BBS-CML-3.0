package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIDropZoneOverlay;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeElement;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeGroup;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * The chrome at the left of the variable rows. A track has a drag handle (to reorder it, or to drop it on another group) and a button
 * to change its type; a group has a drag handle (to put it in another place of the root) and a button for its menu (rename, remove).
 * While dragging, the place the row would land is found from the mouse ({@link VariableDropFinder}): a line between two rows,
 * indented as the group it is in, or the outline of a group when the row would go into it. The drop is made when the mouse is
 * released.
 */
final class VariableTrackHeaderChrome implements IKeyframeTrackHeaderChrome
{

    private final Supplier<List<? extends UIKeyframeElement>> rows;
    private final BiConsumer<Integer, Zone> drop;
    private final IntConsumer changeKind;
    private final Consumer<VariableGroupHeader> groupMenu;
    private final BiConsumer<VariableGroupHeader, Zone> dropGroup;
    private final VariableDropFinder finder;

    private Consumer<VariableGroupHeader> groupLock = (header) -> {};

    private int from = -1;
    private VariableGroupHeader draggedGroup;
    private Zone zone;

    /**
     * @param rows       the sheets in list order
     * @param drop       receives the place of the dragged track and the zone it was dropped on
     * @param changeKind receives the place of the track whose type button was clicked
     * @param groupMenu  opens the menu of a group
     * @param dropGroup  receives a dragged group and the zone it was dropped on
     * @param finder     finds the zone under the mouse
     */
    VariableTrackHeaderChrome(
        Supplier<List<? extends UIKeyframeElement>> rows,
        BiConsumer<Integer, Zone> drop,
        IntConsumer changeKind,
        Consumer<VariableGroupHeader> groupMenu,
        BiConsumer<VariableGroupHeader, Zone> dropGroup,
        VariableDropFinder finder
    )
    {
        this.rows = rows;
        this.drop = drop;
        this.changeKind = changeKind;
        this.groupMenu = groupMenu;
        this.dropGroup = dropGroup;
        this.finder = finder;
    }

    @Override
    public boolean tintsRows()
    {
        return true;
    }

    @Override
    public boolean applies(UIKeyframeElement element)
    {
        return element instanceof UIKeyframeGroup || this.topLevelIndex(element) >= 0;
    }

    /** What the padlock button of a group does (locks or unlocks it). */
    void setGroupLock(Consumer<VariableGroupHeader> groupLock)
    {
        this.groupLock = groupLock;
    }

    @Override
    public boolean hasDragHandle(UIKeyframeElement element)
    {
        return this.topLevelIndex(element) >= 0 || (element instanceof VariableGroupHeader header && !header.locked);
    }

    /** A group row keeps room for its folder icon and fold arrow (and the padlock when it is on), so its name stops before them. */
    @Override
    public int trailingWidth(UIKeyframeElement element, boolean hover)
    {
        if (element instanceof VariableGroupHeader header)
        {
            /* On hover the padlock is the button at the left, so the one at the right is not drawn */
            return 36 + (header.locked && !hover ? 16 : 0);
        }

        return 0;
    }

    /** The padlock of a locked group, left of its folder icon (the button replaces it on hover). */
    @Override
    public void renderExtras(UIContext context, UIKeyframeElement element, int lx, int y, int w, int th, boolean hover)
    {
        if (element instanceof VariableGroupHeader header && header.locked && !hover && th >= 12)
        {
            int x = lx + w - (header.children.isEmpty() ? 16 : 34) - 18;

            context.batcher.icon(Icons.LOCKED, Colors.setA(Colors.WHITE, 0.7F), x, y + th / 2 - 8);
        }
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
        this.zone = null;

        return this.from >= 0 || this.draggedGroup != null;
    }

    @Override
    public void onDragMove(int mouseY, double trackHeight)
    {
    }

    @Override
    public void onDragMove(UIContext context, double trackHeight)
    {
        if (this.isDragging())
        {
            this.zone = this.finder.at(context, this.draggedGroup != null);
        }
    }

    @Override
    public boolean onEndDrag()
    {
        boolean moved = this.isDragging() && this.zone != null;

        if (moved && this.draggedGroup != null)
        {
            this.dropGroup.accept(this.draggedGroup, this.zone);
        }
        else if (moved)
        {
            this.drop.accept(this.from, this.zone);
        }

        this.from = -1;
        this.draggedGroup = null;
        this.zone = null;

        return moved;
    }

    @Override
    public boolean isDragging()
    {
        return this.from >= 0 || this.draggedGroup != null;
    }

    @Override
    public int dragHighlightIndex()
    {
        return -1;
    }

    /** The outline of the group a row would go into, or the line of the place it would land at (indented as its container). */
    @Override
    public void renderDragOverlay(UIContext context, Area area, double trackHeight)
    {
        UIDropZoneOverlay.render(context, area, this.zone, trackHeight, 0);
    }

    /** The button at the left: the type of a track, the menu of a group of the author. */
    @Override
    public int extraButtons(UIKeyframeElement element)
    {
        return element instanceof VariableGroupHeader ? 2 : this.topLevelIndex(element) >= 0 ? 1 : 0;
    }

    @Override
    public Icon extraButtonIcon(UIKeyframeElement element, int index)
    {
        if (element instanceof VariableGroupHeader header)
        {
            return index == 0 ? Icons.EDIT : (header.locked ? Icons.LOCKED : Icons.UNLOCKED);
        }

        return Icons.REFRESH;
    }

    @Override
    public boolean extraButtonActive(UIKeyframeElement element, int index)
    {
        return index == 1 && element instanceof VariableGroupHeader header && header.locked;
    }

    @Override
    public boolean onExtraButton(UIKeyframeElement element, int index)
    {
        if (element instanceof VariableGroupHeader header)
        {
            if (index == 1)
            {
                this.groupLock.accept(header);
            }
            else
            {
                this.groupMenu.accept(header);
            }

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

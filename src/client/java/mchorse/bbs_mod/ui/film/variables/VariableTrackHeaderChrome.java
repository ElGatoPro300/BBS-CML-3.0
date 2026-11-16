package mchorse.bbs_mod.ui.film.variables;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.film.variables.VariableDropZones.Zone;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.IKeyframeTrackHeaderChrome;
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
    /** The indent of the rows inside a group (the dope sheet shifts them by this much). */
    private static final int LINE_INDENT = 10;

    private final Supplier<List<? extends UIKeyframeElement>> rows;
    private final BiConsumer<Integer, Zone> drop;
    private final IntConsumer changeKind;
    private final Consumer<VariableGroupHeader> groupMenu;
    private final BiConsumer<VariableGroupHeader, Zone> dropGroup;
    private final VariableDropFinder finder;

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

    /**
     * The outline of the group a row would go into, or the line of the place it would land at, across the label strip and the graph;
     * the line starts at the indent of its container.
     */
    @Override
    public void renderDragOverlay(UIContext context, Area area, double trackHeight)
    {
        if (this.zone == null)
        {
            return;
        }

        int color = BBSSettings.primaryColor(Colors.A100);

        context.batcher.clip(area.x, area.y, area.ex(), area.ey(), context);

        if (this.zone.into())
        {
            int height = (int) trackHeight;

            context.batcher.box(area.x, this.zone.lineY(), area.ex(), this.zone.lineY() + height, Colors.setA(color, 0.25F));
            context.batcher.outline(area.x, this.zone.lineY(), area.ex(), this.zone.lineY() + height, color, 1);
        }
        else
        {
            int x = area.x + this.zone.depth() * LINE_INDENT;
            int y = this.zone.lineY();

            context.batcher.box(x, y - 1, area.ex(), y + 1, color);
            context.batcher.box(x, y - 4, x + 3, y + 4, color);
        }

        context.batcher.unclip(context);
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

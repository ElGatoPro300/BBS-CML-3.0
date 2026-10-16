package mchorse.bbs_mod.modifiers.ui.picker;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.context.UIActionList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared "All" view of the Add modifier menu. Each category column sits under its
 * category tab icon and is as wide as that tab; the first tab ("All") has no column
 * and shows the number of available modifiers on a single line.
 */
public class UIModifierAllCategoriesView extends UIScrollView
{
    public static final int MAX_VISIBLE_ROWS = 12;

    private static final int COLUMN_WIDTH = 64;
    private static final int ICON_SIZE = 16;
    private static final int ICON_GAP = 2;

    private final List<Column> columns;
    private final List<UIElement> boxes = new ArrayList<>();
    private final List<UIActionList> lists = new ArrayList<>();
    private final UIElement info = new UIElement()
    {
        @Override
        public void render(UIContext context)
        {
            UIModifierAllCategoriesView.this.renderInfo(context, this.area);
        }
    };
    private final int rowHeight;
    private final int available;

    private int contentHeight;

    private ContextAction hovered;
    private int hoveredX;
    private int hoveredY;
    private int hoveredW;

    public UIModifierAllCategoriesView(int rowHeight, List<Column> columns, int available, Consumer<List<ContextAction>> pick)
    {
        super(ScrollDirection.HORIZONTAL);

        this.rowHeight = rowHeight;
        this.columns = columns;
        this.available = available;

        this.add(this.info);

        for (Column column : columns)
        {
            UIElement box = new UIElement();
            UIActionList list = new UIActionList(pick);

            list.setList(new ArrayList<>(column.actions));
            box.add(list);
            this.add(box);

            this.boxes.add(box);
            this.lists.add(list);
        }
    }

    /** Lays columns under their tabs; the first tab slot holds the count on one row. */
    public void layout()
    {
        int rows = 1;

        for (Column column : this.columns)
        {
            rows = Math.max(rows, Math.min(MAX_VISIBLE_ROWS, column.actions.size()));
        }

        int listHeight = rows * this.rowHeight;

        this.contentHeight = listHeight;
        this.info.relative(this).x(0).y(0).w(COLUMN_WIDTH).h(this.rowHeight);

        for (int i = 0; i < this.columns.size(); i++)
        {
            this.boxes.get(i).relative(this).x((i + 1) * COLUMN_WIDTH).y(0).w(COLUMN_WIDTH).h(listHeight);
            this.lists.get(i).relative(this.boxes.get(i)).x(0).y(0).w(1F).h(listHeight);
        }

        this.resize();
    }

    private void renderInfo(UIContext context, Area area)
    {
        FontRenderer font = context.batcher.getFont();
        String count = "+ " + this.available;
        int total = ICON_SIZE + ICON_GAP + font.getWidth(count);
        int x = area.mx() - total / 2;
        int cy = area.y + this.rowHeight / 2;

        context.batcher.icon(Icons.WRENCH, Colors.WHITE, x + ICON_SIZE / 2, cy, 0.5F, 0.5F);
        context.batcher.text(count, x + ICON_SIZE + ICON_GAP, cy - font.getHeight() / 2, Colors.WHITE, false);
    }

    public int getContentWidth()
    {
        return (this.columns.size() + 1) * COLUMN_WIDTH;
    }

    public int getContentHeight()
    {
        return this.contentHeight;
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        this.updateHovered(context);
    }

    /**
     * Draws the hovered row's full label over neighbouring columns. Called from the
     * menu, since the scroll view clips its own children.
     */
    public void renderOverflow(UIContext context)
    {
        if (this.hovered == null)
        {
            return;
        }

        FontRenderer font = context.batcher.getFont();
        int width = this.hovered.getWidth(font);

        if (width <= this.hoveredW)
        {
            return;
        }

        context.batcher.box(this.hoveredX, this.hoveredY, this.hoveredX + width, this.hoveredY + this.rowHeight, Colors.A90);
        this.hovered.render(context, font, this.hoveredX, this.hoveredY, width, this.rowHeight, false, false);
    }

    private void updateHovered(UIContext context)
    {
        this.hovered = null;

        if (!this.area.isInside(context))
        {
            return;
        }

        for (UIActionList list : this.lists)
        {
            if (!list.area.isInside(context))
            {
                continue;
            }

            int scroll = (int) list.scroll.getScroll();
            int index = (context.mouseY - list.area.y + scroll) / this.rowHeight;
            List<ContextAction> rows = list.getList();

            if (index < 0 || index >= rows.size())
            {
                return;
            }

            this.hovered = rows.get(index);
            this.hoveredX = list.area.x;
            this.hoveredY = list.area.y + index * this.rowHeight - scroll;
            this.hoveredW = list.area.w;

            return;
        }
    }

    public static class Column
    {
        public final List<ContextAction> actions;

        public Column(List<ContextAction> actions)
        {
            this.actions = actions;
        }
    }
}

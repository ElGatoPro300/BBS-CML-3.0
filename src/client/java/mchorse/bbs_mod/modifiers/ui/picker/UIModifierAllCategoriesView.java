package mchorse.bbs_mod.modifiers.ui.picker;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.context.UIActionList;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.context.ColorfulContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Shared "All" view of the Add modifier menu. Each category column sits under its
 * category tab icon and is as wide as that tab. In compact mode the rows show only the
 * icon and the first two letters, and the full name appears while hovering. A category
 * that is alone has no neighbours to leave room for, so it is as wide as its names.
 */
public class UIModifierAllCategoriesView extends UIScrollView
{
    public static final int MAX_VISIBLE_ROWS = 12;

    private static final int COLUMN_WIDTH = 72;
    private static final int TEXT_OFFSET = 22;
    private static final int COMPACT_PADDING = 4;
    private static final int ICON_ONLY_WIDTH = 20;

    private final List<Column> columns;
    private final List<UIElement> boxes = new ArrayList<>();
    private final List<UIActionList> lists = new ArrayList<>();
    private final int rowHeight;
    /** Whether the rows are cut short. The ones of a category that is alone are not. */
    private final boolean compact;
    /** The width of every column of the menu follows the compact settings, also where the rows are whole. */
    private final boolean compactWidth;
    /** The menu of the modifiers: the most that a category that is alone can take. */
    private final Widest widest;
    /* Letters of the name a compact row shows next to its icon; 0 leaves the icon alone */
    private final int letters;

    private int columnWidth = COLUMN_WIDTH;

    private int contentHeight;

    private ContextAction hovered;
    private int hoveredX;
    private int hoveredY;
    private int hoveredW;

    public UIModifierAllCategoriesView(int rowHeight, List<Column> columns, boolean compact, Widest widest, Consumer<List<ContextAction>> pick)
    {
        super(ScrollDirection.HORIZONTAL);

        this.rowHeight = rowHeight;
        this.columns = columns;
        this.compact = compact && columns.size() > 1;
        this.compactWidth = compact;
        this.widest = widest;
        this.letters = Math.max(0, BBSSettings.modifiersCompactPickerLetters == null ? 2 : BBSSettings.modifiersCompactPickerLetters.get());

        for (Column column : columns)
        {
            UIElement box = new UIElement();
            UIActionList list = new UIActionList(pick);

            list.setList(this.compact ? toCompact(column.actions, this.letters) : new ArrayList<>(column.actions));
            box.add(list);
            this.add(box);

            this.boxes.add(box);
            this.lists.add(list);
        }
    }

    private static List<ContextAction> toCompact(List<ContextAction> actions, int letters)
    {
        List<ContextAction> compact = new ArrayList<>();

        for (ContextAction action : actions)
        {
            compact.add(action instanceof ColorfulContextAction colorful ? new CompactAction(colorful, letters) : action);
        }

        return compact;
    }

    private static String compactLabel(String name, int letters)
    {
        if (letters <= 0)
        {
            return "";
        }

        return name.length() > letters ? name.substring(0, letters) + "..." : name;
    }

    public void measure(FontRenderer font)
    {
        List<ContextAction> actions = this.columns.stream().flatMap((column) -> column.actions.stream()).toList();

        this.columnWidth = this.getColumnWidth(font, actions.stream().map((action) -> action.label).toList());

        if (this.isSingle())
        {
            int whole = actions.stream().mapToInt((action) -> action.getWidth(font)).max().orElse(0);
            int limit = this.widest.columns() * this.getColumnWidth(font, this.widest.names());

            this.columnWidth = Math.max(this.columnWidth, Math.min(whole, limit));
        }
    }

    /** Compact columns are as wide as their longest short label, without spare margin. */
    private int getColumnWidth(FontRenderer font, List<IKey> names)
    {
        if (!this.compactWidth)
        {
            return COLUMN_WIDTH;
        }

        if (this.letters <= 0)
        {
            return ICON_ONLY_WIDTH;
        }

        return TEXT_OFFSET + names.stream().mapToInt((name) -> font.getWidth(compactLabel(name.get(), this.letters))).max().orElse(0) + COMPACT_PADDING;
    }

    /** Whether there is only one category. */
    public boolean isSingle()
    {
        return this.columns.size() == 1;
    }

    /** Lays columns under their tabs. */
    public void layout()
    {
        int rows = 1;

        for (Column column : this.columns)
        {
            rows = Math.max(rows, Math.min(MAX_VISIBLE_ROWS, column.actions.size()));
        }

        int listHeight = rows * this.rowHeight;

        this.contentHeight = listHeight;

        for (int i = 0; i < this.columns.size(); i++)
        {
            this.boxes.get(i).relative(this).x(i * this.columnWidth).y(0).w(this.columnWidth).h(listHeight);
            this.lists.get(i).relative(this.boxes.get(i)).x(0).y(0).w(1F).h(listHeight);
        }

        this.resize();
    }

    public int getContentWidth()
    {
        return this.columns.size() * this.columnWidth;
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
        ContextAction shown = this.hovered instanceof CompactAction compact ? compact.full : this.hovered;
        String name = shown.label.get();

        /* A label cut short is restored even when the full text fits the column, as "..." can be wider than the letters it hides */
        boolean cut = this.compact && !compactLabel(name, this.letters).equals(name);
        int width = Math.max(shown.getWidth(font), this.hoveredW);

        if (!cut && width <= this.hoveredW)
        {
            return;
        }

        context.batcher.box(this.hoveredX, this.hoveredY, this.hoveredX + width, this.hoveredY + this.rowHeight, Colors.A90);
        shown.render(context, font, this.hoveredX, this.hoveredY, width, this.rowHeight, true, false);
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

    /** Row showing the icon and the first letters of the original row's label. */
    private static class CompactAction extends ColorfulContextAction
    {
        private final ColorfulContextAction full;
        private final int letters;

        public CompactAction(ColorfulContextAction full, int letters)
        {
            super(full.icon, full.label, full.runnable, full.color);

            this.full = full;
            this.letters = letters;
            this.enabled = full.enabled;
            this.tooltip = full.tooltip;
            this.tooltipColor = full.tooltipColor;
        }

        @Override
        public void render(UIContext context, FontRenderer font, int x, int y, int w, int h, boolean hover, boolean selected)
        {
            this.renderBackground(context, x, y, w, h, hover && this.enabled, selected);

            int color = this.enabled ? Colors.WHITE : 0x80ffffff;
            String name = this.label.get();
            String text = compactLabel(name, this.letters);

            context.batcher.icon(this.icon, color, x + 2, y + h / 2, 0, 0.5F);
            context.batcher.text(font.limitToWidth(text, w - TEXT_OFFSET), x + TEXT_OFFSET, y + (h - font.getHeight()) / 2 + 1, color, false);
        }
    }

    /** The widest menu, as a number of columns and the names of what is in them. */
    public record Widest(int columns, List<IKey> names)
    {}

    public static class Column
    {
        public final List<ContextAction> actions;

        public Column(List<ContextAction> actions)
        {
            this.actions = actions;
        }
    }
}

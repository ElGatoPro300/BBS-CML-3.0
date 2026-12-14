package mchorse.bbs_mod.ui.forms.library;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.FormFavorites;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.forms.UIFormList;
import mchorse.bbs_mod.ui.forms.categories.UIFormCategory;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.context.UIContextMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.function.Supplier;

/** Shared tiles for category drawers and direct search results. */
public class UIFormLibraryGrid extends UIElement
{
    public static final int TILE_W = 70;
    public static final int TILE_H = 104;
    public static final int GAP = 6;

    public record Entry(UIFormCategory category, Form form)
    {}

    private final UIFormList list;
    private final Supplier<List<Entry>> entries;
    private final boolean showOrigin;
    private UIFormCategory contextCategory;

    public UIFormLibraryGrid(UIFormList list, Supplier<List<Entry>> entries, boolean showOrigin)
    {
        this.list = list;
        this.entries = entries;
        this.showOrigin = showOrigin;
    }

    private int columns()
    {
        return Math.max(1, (this.area.w + GAP) / (TILE_W + GAP));
    }

    private int startX()
    {
        int width = this.columns() * (TILE_W + GAP) - GAP;

        return this.area.x + Math.max(0, (this.area.w - width) / 2);
    }

    public int targetHeight()
    {
        int rows = (this.entries.get().size() + this.columns() - 1) / this.columns();

        return rows * (TILE_H + GAP);
    }

    public int hoveredIndex(UIContext context)
    {
        int x = context.mouseX - this.startX();
        int y = context.mouseY - this.area.y;

        if (!this.area.isInside(context) || x < 0 || y < 0
            || x % (TILE_W + GAP) >= TILE_W || y % (TILE_H + GAP) >= TILE_H)
        {
            return -1;
        }

        int column = x / (TILE_W + GAP);
        int index = y / (TILE_H + GAP) * this.columns() + column;

        return column < this.columns() && index < this.entries.get().size() ? index : -1;
    }

    public Entry hovered(UIContext context)
    {
        int index = this.hoveredIndex(context);

        return index < 0 ? null : this.entries.get().get(index);
    }

    public boolean isAfter(UIContext context)
    {
        return (context.mouseX - this.startX()) % (TILE_W + GAP) >= TILE_W / 2;
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        Entry entry = this.hovered(context);

        if (entry == null)
        {
            return false;
        }

        this.contextCategory = entry.category();

        if (context.mouseButton == 0)
        {
            entry.category().select(entry.form(), true);
            this.list.drag.arm(context, entry);
            return true;
        }
        else if (context.mouseButton == 1)
        {
            entry.category().select(entry.form(), false);
            return this.mouseClickedContextMenu(context);
        }

        return false;
    }

    @Override
    public UIContextMenu createContextMenu(UIContext context)
    {
        return this.contextCategory == null ? null : this.contextCategory.createContextMenu(context);
    }

    @Override
    public void render(UIContext context)
    {
        List<Entry> items = this.entries.get();
        FontRenderer font = context.batcher.getFont();
        int hovered = this.hoveredIndex(context);

        for (int i = 0; i < items.size(); i++)
        {
            int x = this.startX() + i % this.columns() * (TILE_W + GAP);
            int y = this.area.y + i / this.columns() * (TILE_H + GAP);
            int screenY = y - (int) this.list.forms.scroll.getScroll();

            if (screenY + TILE_H < this.list.forms.area.y || screenY > this.list.forms.area.ey())
            {
                continue;
            }

            Entry entry = items.get(i);
            boolean selected = entry.category().selected == entry.form();
            int color = BBSSettings.primaryColor.get();
            int background = selected || i == hovered ? Colors.A25 | color : BBSSettings.surfaceRecessed();

            context.batcher.box(x, y, x + TILE_W, y + TILE_H, background);
            context.batcher.outline(x, y, x + TILE_W, y + TILE_H,
                selected || i == hovered ? Colors.A100 | color : BBSSettings.outlineFor(background));
            context.batcher.clip(x + 1, y + 1, TILE_W - 2, TILE_H - 2, context);

            if (entry.category().category instanceof UserFormCategory)
            {
                FormUtilsClient.renderUICached(entry.form(), context, x, y, x + TILE_W, y + TILE_H - 18, i == hovered);
            }
            else
            {
                FormUtilsClient.renderUI(entry.form(), context, x, y, x + TILE_W, y + TILE_H - 18);
            }

            String name = font.limitToWidth(entry.form().getDisplayName(), TILE_W - 6);

            context.batcher.textCard(name, x + 3, y + TILE_H - (this.showOrigin ? 22 : 12), Colors.WHITE, Colors.A75);

            if (this.showOrigin)
            {
                String origin = font.limitToWidth(this.list.categoryPath(entry.category()), TILE_W - 6);

                context.batcher.textCard(origin, x + 3, y + TILE_H - 11, Colors.LIGHTEST_GRAY, Colors.A75);
            }

            if (FormFavorites.isFavorite(entry.form()))
            {
                context.batcher.icon(Icons.FIVE_STAR, Colors.YELLOW | Colors.A100, x + TILE_W - 3, y + 3, 1F, 0F);
            }

            context.batcher.unclip(context);

            if (this.list.drag.isInsertionTarget(entry))
            {
                int lineX = this.list.drag.isAfter() ? x + TILE_W : x - 2;

                context.batcher.box(lineX, y, lineX + 2, y + TILE_H, Colors.A100 | color);
            }
        }
    }
}

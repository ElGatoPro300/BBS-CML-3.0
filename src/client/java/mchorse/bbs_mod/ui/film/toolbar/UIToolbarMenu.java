package mchorse.bbs_mod.ui.film.toolbar;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.dashboard.panels.UIHomeBackground;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.EventPropagation;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Scroll;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.utils.colors.Colors;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import java.util.List;

/**
 * Popup of a toolbar section, placed in screen coordinates on the overlay. A submenu is a child of the menu that owns it,
 * so it receives the events first and is drawn on top.
 */
class UIToolbarMenu extends UIElement
{
    private final UITimelineToolbar toolbar;
    private final UIToolbarMenu parentMenu;
    private final List<ToolbarItem> items;
    private final Scroll scroll;
    private UIToolbarMenu submenu;
    private int submenuIndex = -1;
    private boolean openedLeft;
    private int shortcutColumn;
    private int arrowColumn;

    UIToolbarMenu(UITimelineToolbar toolbar, UIToolbarMenu parentMenu, List<ToolbarItem> items)
    {
        super();

        this.toolbar = toolbar;
        this.parentMenu = parentMenu;
        this.items = items;
        this.scroll = new Scroll(this.area, 0, ScrollDirection.VERTICAL);
        this.scroll.cancelScrollEdge = true;
        this.mouseEventPropagataion(EventPropagation.BLOCK_INSIDE);
    }

    /** Measures the rows and places the popup next to its anchor. */
    void open(UIContext context, TimelineToolbarLayout.Rect anchor, TimelineToolbarDock dock)
    {
        FontRenderer font = context.batcher.getFont();
        int labels = 0;
        int shortcuts = 0;
        int height = TimelineToolbarStyle.MENU_PADDING * 2;
        boolean submenus = false;

        for (ToolbarItem item : this.items)
        {
            height += this.getHeight(item);

            if (item.isSeparator())
            {
                continue;
            }

            labels = Math.max(labels, font.getWidth(item.getLabel().get()));
            submenus |= item.hasChildren();

            if (item.getShortcutText() != null)
            {
                shortcuts = Math.max(shortcuts, font.getWidth(item.getShortcutText()));
            }
        }

        this.shortcutColumn = TimelineToolbarStyle.ITEM_PADDING + TimelineToolbarStyle.ICON_SLOT
            + TimelineToolbarStyle.ICON_GAP + labels + TimelineToolbarStyle.SHORTCUT_GAP;

        int end = this.shortcutColumn + shortcuts + (submenus ? TimelineToolbarStyle.ARROW_GAP + TimelineToolbarStyle.ARROW_WIDTH : 0);

        this.arrowColumn = end - TimelineToolbarStyle.ARROW_WIDTH;

        int width = Math.max(TimelineToolbarStyle.MENU_MIN_WIDTH, end + TimelineToolbarStyle.ITEM_PADDING + TimelineToolbarStyle.MENU_EXTRA_WIDTH);
        int visible = Math.min(height, context.menu.height - TimelineToolbarStyle.SCREEN_MARGIN * 2);
        TimelineToolbarLayout.Rect rect = TimelineToolbarLayout.popup(anchor, dock, width, visible,
            context.menu.width, context.menu.height, TimelineToolbarStyle.SCREEN_MARGIN, TimelineToolbarStyle.MENU_GAP);

        this.area.set(rect.x(), rect.y(), rect.w(), rect.h());
        this.openedLeft = rect.x() < anchor.x();
        this.scroll.scrollSize = height;
        this.scroll.setScroll(0D);
    }

    /** Whether this popup or one of its submenus covers the point. */
    boolean containsPoint(int x, int y)
    {
        return this.area.isInside(x, y) || (this.submenu != null && this.submenu.containsPoint(x, y));
    }

    /** Menus are placed by hand, so there is no flex to apply. */
    @Override
    public void resize()
    {}

    private int getHeight(ToolbarItem item)
    {
        return item.isSeparator() ? TimelineToolbarStyle.SEPARATOR_HEIGHT : TimelineToolbarStyle.ITEM_HEIGHT;
    }

    private int getFirstRowY()
    {
        return this.area.y + TimelineToolbarStyle.MENU_PADDING - (int) this.scroll.getScroll();
    }

    private int getIndex(int x, int y)
    {
        if (!this.area.isInside(x, y))
        {
            return -1;
        }

        int rowY = this.getFirstRowY();

        for (int i = 0; i < this.items.size(); i++)
        {
            int h = this.getHeight(this.items.get(i));

            if (y >= rowY && y < rowY + h)
            {
                return i;
            }

            rowY += h;
        }

        return -1;
    }

    private TimelineToolbarLayout.Rect getRow(int index)
    {
        int rowY = this.getFirstRowY();

        for (int i = 0; i < index; i++)
        {
            rowY += this.getHeight(this.items.get(i));
        }

        return new TimelineToolbarLayout.Rect(this.area.x, rowY, this.area.w, this.getHeight(this.items.get(index)));
    }

    /* Submenus */

    private void openSubmenu(UIContext context, int index)
    {
        this.closeSubmenu();
        this.submenu = new UIToolbarMenu(this.toolbar, this, this.items.get(index).getChildren());
        this.submenuIndex = index;
        this.add(this.submenu);
        this.submenu.open(context, this.getRow(index), TimelineToolbarDock.LEFT);
    }

    private void closeSubmenu()
    {
        if (this.submenu != null)
        {
            this.remove(this.submenu);
            this.submenu = null;
        }

        this.submenuIndex = -1;
    }

    /** The way from a submenu row to its popup, across the gap between them. */
    private boolean isOnTheWayToSubmenu(int x, int y)
    {
        TimelineToolbarLayout.Rect row = this.getRow(this.submenuIndex);
        Area child = this.submenu.area;
        int padding = TimelineToolbarStyle.BRIDGE_PADDING;
        int from = this.submenu.openedLeft ? child.ex() - padding : row.x() + row.w() - padding;
        int to = this.submenu.openedLeft ? row.x() + padding : child.x + padding;

        return x >= Math.min(from, to) && x < Math.max(from, to)
            && y >= Math.min(row.y(), child.y) - padding && y < Math.max(row.y() + row.h(), child.ey()) + padding;
    }

    private void updateHover(UIContext context)
    {
        int x = context.mouseX;
        int y = context.mouseY;

        if (this.submenu != null && (this.submenu.containsPoint(x, y) || (!this.area.isInside(x, y) && this.isOnTheWayToSubmenu(x, y))))
        {
            return;
        }

        int index = this.getIndex(x, y);

        if (index < 0 || !this.items.get(index).hasChildren() || !this.items.get(index).isEnabled())
        {
            this.closeSubmenu();
        }
        else if (index != this.submenuIndex)
        {
            this.openSubmenu(context, index);
        }
    }

    private boolean isPointerFarAway(UIContext context)
    {
        Area bar = this.toolbar.area;
        TimelineToolbarLayout.Rect barRect = new TimelineToolbarLayout.Rect(context.globalX(bar.x), context.globalY(bar.y), bar.w, bar.h);
        double distance = barRect.distance(context.mouseX, context.mouseY);

        for (UIToolbarMenu menu = this; menu != null; menu = menu.submenu)
        {
            Area a = menu.area;

            distance = Math.min(distance, new TimelineToolbarLayout.Rect(a.x, a.y, a.w, a.h).distance(context.mouseX, context.mouseY));
        }

        return distance > TimelineToolbarStyle.DISMISS_DISTANCE;
    }

    /* Input */

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            /* A click outside closes the menus and goes on to whatever is there; the bar handles its own buttons */
            if (this.parentMenu == null && this.toolbar.getSectionIndex(context.mouseX, context.mouseY) < 0)
            {
                this.toolbar.closeMenu();
            }

            return false;
        }

        if (this.scroll.mouseClicked(context))
        {
            return true;
        }

        if (context.mouseButton == 1)
        {
            this.toolbar.closeMenu();

            return true;
        }

        int index = this.getIndex(context.mouseX, context.mouseY);

        if (index >= 0 && context.mouseButton == 0)
        {
            ToolbarItem item = this.items.get(index);

            if (!item.isSeparator() && item.isEnabled() && item.hasAction())
            {
                this.toolbar.closeMenu();
                item.run();
            }
        }

        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        this.scroll.mouseReleased(context);

        return false;
    }

    @Override
    protected boolean subMouseScrolled(UIContext context)
    {
        if (!this.area.isInside(context))
        {
            return false;
        }

        if (this.scroll.mouseScroll(context))
        {
            this.closeSubmenu();
        }

        return true;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (context.isPressed(InputCodes.KEY_ESCAPE))
        {
            this.toolbar.closeMenu();

            return true;
        }

        return false;
    }

    /* Rendering */

    @Override
    public void render(UIContext context)
    {
        if (this.parentMenu == null && (!this.toolbar.canBeSeen() || this.isPointerFarAway(context)))
        {
            this.toolbar.closeMenu();

            return;
        }

        this.scroll.drag(context);
        this.updateHover(context);

        /* Text drawn below writes depth, which would eat pixels of the text of the popup */
        context.batcher.flush();
        GlStateManager._depthMask(true);
        DepthConvention.clearDepth();

        this.renderBackground(context);

        context.batcher.clip(this.area, context);
        this.renderRows(context);
        context.batcher.unclip(context);

        this.scroll.renderScrollbar(context.batcher);

        if (this.area.isInside(context))
        {
            context.tooltip.set(context, null);
        }

        super.render(context);

        this.renderDisabledReason(context);
    }

    private void renderBackground(UIContext context)
    {
        Area a = this.area;
        int shadow = BBSSettings.surfaceColor();

        context.batcher.dropShadow(a.x, a.y, a.ex(), a.ey(), 10, Colors.A25 | shadow, shadow);

        if (BBSSettings.isSurfaceBlur())
        {
            UIHomeBackground.renderAuroraSurface(context, a);
        }
        else
        {
            a.render(context.batcher, BBSSettings.surfaceDark());
        }

        context.batcher.outline(a.x, a.y, a.ex(), a.ey(), BBSSettings.surfaceOutline());
    }

    private void renderRows(UIContext context)
    {
        boolean onSubmenu = this.submenu != null && this.submenu.containsPoint(context.mouseX, context.mouseY);
        int hovered = onSubmenu ? -1 : this.getIndex(context.mouseX, context.mouseY);
        int y = this.getFirstRowY();

        for (int i = 0; i < this.items.size(); i++)
        {
            ToolbarItem item = this.items.get(i);
            int h = this.getHeight(item);

            if (item.isSeparator())
            {
                int padding = TimelineToolbarStyle.ITEM_PADDING;

                context.batcher.box(this.area.x + padding, y + h / 2, this.area.ex() - padding, y + h / 2 + 1, BBSSettings.surfaceOutline());
            }
            else
            {
                this.renderRow(context, i, y, i == hovered || i == this.submenuIndex);
            }

            y += h;
        }
    }

    private void renderRow(UIContext context, int index, int y, boolean highlighted)
    {
        ToolbarItem item = this.items.get(index);
        FontRenderer font = context.batcher.getFont();
        boolean enabled = item.isEnabled();
        int color = enabled ? Colors.WHITE : Colors.DARK_GRAY;
        int x = this.area.x;
        int h = TimelineToolbarStyle.ITEM_HEIGHT;
        int textY = y + (h - font.getHeight()) / 2 + 1;
        int iconX = x + TimelineToolbarStyle.ITEM_PADDING;

        if (highlighted && enabled)
        {
            context.batcher.box(x, y, this.area.ex(), y + h, BBSSettings.primaryColor(Colors.A50));
        }

        if (item.isDestructive())
        {
            context.batcher.box(x, y, x + 2, y + h, Colors.RED);
            context.batcher.gradientHBox(x + 2, y, x + 20, y + h, Colors.setA(Colors.RED, 0.25F), 0);
        }

        if (item.getIcon() != null)
        {
            context.batcher.icon(item.getIcon(), color, iconX + TimelineToolbarStyle.ICON_SLOT / 2, y + h / 2, 0.5F, 0.5F);
        }

        context.batcher.text(item.getLabel().get(), iconX + TimelineToolbarStyle.ICON_SLOT + TimelineToolbarStyle.ICON_GAP, textY, color, false);

        if (item.getShortcutText() != null)
        {
            int shortcutColor = enabled ? Colors.GRAY : Colors.DARK_GRAY;

            context.batcher.text(item.getShortcutText(), x + this.shortcutColumn, textY, shortcutColor, false);
        }

        if (item.hasChildren())
        {
            boolean left = index == this.submenuIndex && this.submenu.openedLeft;

            context.batcher.text(left ? "<" : ">", x + this.arrowColumn, textY, color, false);
        }
    }

    private void renderDisabledReason(UIContext context)
    {
        int index = this.getIndex(context.mouseX, context.mouseY);

        if (index < 0 || this.items.get(index).isSeparator() || this.items.get(index).isEnabled())
        {
            return;
        }

        IKey reason = this.items.get(index).getDisabledReason();

        if (reason != null)
        {
            context.batcher.textCard(reason.get(), context.mouseX + 8, context.mouseY + 12, Colors.RED, Colors.A75);
        }
    }
}

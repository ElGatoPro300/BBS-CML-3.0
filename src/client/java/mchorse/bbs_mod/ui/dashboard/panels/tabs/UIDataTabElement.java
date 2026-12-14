package mchorse.bbs_mod.ui.dashboard.panels.tabs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIClickable;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

public class UIDataTabElement extends UIClickable<UIDataTabElement>
{
    private static final int RIGHT_GAP = 0;
    private static final int ICON_X = 4;
    private static final int ICON_SIZE = 12;
    private static final int ICON_GAP = 7;
    private static final int TEXT_X = ICON_X + ICON_SIZE + ICON_GAP;
    private static final int TEXT_RIGHT_PADDING = 6;
    private static final int IDLE_TOP_MARGIN = 2;
    /** The X is drawn by hand rather than stamped from the icon atlas, so it can stay this thin. */
    private static final int CLOSE_SIZE = 7;
    private static final int CLOSE_HIT = 12;
    private static final int CLOSE_GAP = 5;
    private static final int CLOSE_ZONE = CLOSE_HIT + TEXT_RIGHT_PADDING;

    /** Shared with the add button so its icon dims and brightens exactly like the X does. */
    public static final int ICON_IDLE = Colors.setA(Colors.WHITE, 0.6F);
    private static final int LABEL_IDLE = Colors.setA(Colors.WHITE, 0.7F);

    private IKey label;
    private Icon icon;
    private DataTab tab;
    /** Panel the tab belongs to, which may not be the panel showing the strip. */
    private UIDataDashboardPanel<?> panel;

    public UIDataTabElement(UIDataDashboardPanel<?> panel, int h)
    {
        super(null);

        this.panel = panel;
        this.h(h);
        this.label = IKey.raw("");
        this.icon = Icons.FOLDER;

        this.callback = (b) -> this.activate();

        this.context((menu) ->
        {
            menu.action(Icons.CLOSE, UIKeys.PANELS_TABS_CONTEXT_CLOSE_OTHERS, this::closeOtherTabs);
            menu.action(Icons.ARROW_LEFT, UIKeys.PANELS_TABS_CONTEXT_CLOSE_LEFT, this::closeTabsLeft);
            menu.action(Icons.ARROW_RIGHT, UIKeys.PANELS_TABS_CONTEXT_CLOSE_RIGHT, this::closeTabsRight);
        });
    }

    /**
     * Backdrop for anything in the strip that is not the selected tab: bright along the
     * top edge, fading down. Shared with the add button so the two stay in step.
     */
    public static void renderIdleGradient(UIContext context, Area area, boolean hover)
    {
        int top = hover ? 0x35ffffff : 0x22ffffff;
        int bottom = hover ? 0x14ffffff : 0x0affffff;

        /* The selected tab fades out towards its top edge, so it reads as starting lower
         * than it does. Inset this one to match, otherwise the two look misaligned. */
        context.batcher.gradientVBox(area.x, area.y + IDLE_TOP_MARGIN, area.ex(), area.ey(), top, bottom);
    }

    public static int measureWidth(FontRenderer font, IKey label)
    {
        return TEXT_X + font.getWidth(label.get()) + CLOSE_ZONE + RIGHT_GAP;
    }

    public void setTab(UIDataDashboardPanel<?> panel, DataTab tab, IKey label, Icon icon)
    {
        this.panel = panel;
        this.tab = tab;
        this.label = label;
        this.icon = icon;
    }

    /** Focus this tab, switching dashboard panels first when it lives in another one. */
    private void activate()
    {
        UIDashboard dashboard = this.panel.dashboard;

        if (dashboard.getPanels().panel != this.panel)
        {
            dashboard.setPanel(this.panel);
        }

        this.panel.switchTab(this.tab);
    }

    /**
     * Closing a tab syncs its own panel's strip, but the strip on screen may belong to
     * a different panel, so it has to be nudged too.
     */
    private void resyncActive()
    {
        UIDashboardPanel active = this.panel.dashboard.getPanels().panel;

        if (active instanceof UIDataDashboardPanel<?> data && data.tabBar != null)
        {
            data.tabBar.sync();
        }
    }

    private void closeOtherTabs()
    {
        this.panel.closeOtherTabs(this.tab);
        this.resyncActive();
    }

    private void closeTabsLeft()
    {
        this.panel.closeTabsLeft(this.tab);
        this.resyncActive();
    }

    private void closeTabsRight()
    {
        this.panel.closeTabsRight(this.tab);
        this.resyncActive();
    }

    @Override
    protected UIDataTabElement get()
    {
        return this;
    }

    /**
     * The last remaining home tab has nothing to close down to, so it gets no button.
     * A lone project tab keeps one -- closing it empties the tab back to home.
     */
    private boolean canClose()
    {
        return this.tab != null && (this.panel.tabs.size() > 1 || !this.panel.isNewTab(this.tab));
    }

    private int getCloseX()
    {
        return this.area.ex() - RIGHT_GAP - CLOSE_GAP - CLOSE_HIT;
    }

    private boolean isOverClose(UIContext context)
    {
        int x = this.getCloseX();
        int y = this.area.my() - CLOSE_HIT / 2;

        return context.mouseX >= x && context.mouseX < x + CLOSE_HIT
            && context.mouseY >= y && context.mouseY < y + CLOSE_HIT;
    }

    private void renderClose(UIContext context, int color)
    {
        int x = this.getCloseX() + (CLOSE_HIT - CLOSE_SIZE) / 2;
        int y = this.area.my() - CLOSE_SIZE / 2;

        for (int i = 0; i < CLOSE_SIZE; i++)
        {
            int mirror = CLOSE_SIZE - 1 - i;

            context.batcher.box(x + i, y + i, x + i + 1, y + i + 1, color);

            /* The two diagonals meet in the middle; drawing that pixel twice blends it brighter */
            if (mirror != i)
            {
                context.batcher.box(x + mirror, y + i, x + mirror + 1, y + i + 1, color);
            }
        }
    }

    @Override
    public boolean subMouseClicked(UIContext context)
    {
        boolean closing = context.mouseButton == 2
            || (context.mouseButton == 0 && this.canClose() && this.isOverClose(context));

        if (closing && this.area.isInside(context))
        {
            this.panel.closeTab(this.tab);
            this.resyncActive();

            return true;
        }

        return super.subMouseClicked(context);
    }

    @Override
    protected void renderSkin(UIContext context)
    {
        boolean active = this.tab != null && this.tab == this.panel.getCurrentDataTab()
            && this.panel.dashboard.getPanels().panel == this.panel;
        boolean hover = this.hover;

        int ex = this.area.ex() - RIGHT_GAP;

        if (active)
        {
            int color = BBSSettings.primaryColor.get();

            context.batcher.box(this.area.x, this.area.ey() - 2, ex, this.area.ey(), Colors.A100 | color);
            context.batcher.gradientVBox(this.area.x, this.area.y, ex, this.area.ey() - 2, color, Colors.A75 | color);
        }
        else
        {
            renderIdleGradient(context, this.area, hover);
        }

        FontRenderer font = context.batcher.getFont();
        boolean unsaved = this.tab != null && this.tab == this.panel.getCurrentDataTab() && this.panel.hasUnsavedChanges();
        int dotSpace = unsaved ? 8 : 0;
        String text = font.limitToWidth(this.label.get(), Math.max(0, this.area.w - RIGHT_GAP - TEXT_X - CLOSE_ZONE - dotSpace));
        int fg = active ? Colors.WHITE : LABEL_IDLE;

        context.batcher.icon(this.icon, fg, this.area.x + ICON_X, this.area.my(), 0F, 0.5F);
        context.batcher.text(text, this.area.x + TEXT_X, this.area.my() - font.getHeight() / 2, fg);

        if (unsaved)
        {
            int dotX = Math.min(this.area.x + TEXT_X + font.getWidth(text) + 4, this.getCloseX() - 6);
            int dotY = this.area.my() - 2;

            context.batcher.box(dotX, dotY, dotX + 4, dotY + 4, 0xFFFFB74D);
        }

        if (this.canClose())
        {
            this.renderClose(context, this.isOverClose(context) ? Colors.WHITE : ICON_IDLE);
        }
    }
}

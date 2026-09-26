package mchorse.bbs_mod.ui.framework.elements.context;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.context.ColorfulContextAction;
import mchorse.bbs_mod.ui.utils.context.ContextAction;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Reusable context menu featuring an icon tab bar with vertical 1px separators,
 * an horizontal divider, and dynamic action list swapping with automatic sizing.
 */
public class UITabbedContextMenu extends UISimpleContextMenu
{
    /**
     * Tab entry holding tooltip, icon, and actions.
     */
    public static class Tab
    {
        public final IKey tooltip;
        public final Icon icon;
        public final List<ContextAction> actions = new ArrayList<>();
        public UITabButton button;

        public Tab(IKey tooltip, Icon icon)
        {
            this.tooltip = tooltip;
            this.icon = icon;
        }

        public Tab action(ContextAction action)
        {
            this.actions.add(action);

            return this;
        }

        public Tab action(Icon icon, IKey label, int color, Runnable runnable)
        {
            this.actions.add(new ColorfulContextAction(icon, label, runnable, color));

            return this;
        }

        public Tab action(Icon icon, IKey label, Runnable runnable)
        {
            this.actions.add(new ContextAction(icon, label, runnable));

            return this;
        }
    }

    /**
     * Icon button rendered inside the tab row with active highlight and 1px separator.
     */
    public static class UITabButton extends UIButton
    {
        public final Icon icon;
        public final IKey tooltip;
        private boolean active;
        private boolean noSeparator;

        public UITabButton(IKey label, IKey tooltip, Icon icon, Consumer<UIButton> callback)
        {
            super(label, callback);

            this.tooltip = tooltip;
            this.icon = icon;
            this.tooltip(this.tooltip, Direction.TOP);
        }

        public void noSeparator()
        {
            this.noSeparator = true;
        }

        public void setActive(boolean active)
        {
            this.active = active;
        }

        public boolean isActive()
        {
            return this.active;
        }

        @Override
        protected void renderSkin(UIContext context)
        {
            boolean enabled = this.isEnabled();
            int primary = BBSSettings.primaryColor.get();
            int color = this.active ? primary : 0;
            int iconColor = this.active ? Colors.WHITE : 0xddffffff;

            if (!enabled)
            {
                iconColor = 0x80404040;
            }
            else if (this.hover)
            {
                color = this.active ? Colors.mulRGB(primary, 0.9F) : Colors.A25;
                iconColor = Colors.WHITE;
            }

            if (color != 0)
            {
                this.area.render(context.batcher, this.active ? (color | Colors.A100) : color);
            }

            if (!this.noSeparator)
            {
                context.batcher.box(this.area.ex() - 1, this.area.y + 2, this.area.ex(), this.area.ey() - 2, 0x22ffffff);
            }

            context.batcher.icon(this.icon, iconColor, this.area.mx(), this.area.my(), 0.5F, 0.5F);
        }
    }

    protected final List<Tab> tabs = new ArrayList<>();
    protected UIElement tabRow;
    protected UIElement separator;
    protected Tab activeTab;
    protected Runnable onClose;

    public UITabbedContextMenu()
    {
        this(null);
    }

    public UITabbedContextMenu(Runnable onClose)
    {
        super();

        this.onClose = onClose;
    }

    public Tab tab(IKey tooltip, Icon icon)
    {
        Tab tab = new Tab(tooltip, icon);

        this.tabs.add(tab);

        return tab;
    }

    public UITabbedContextMenu addTab(Tab tab)
    {
        this.tabs.add(tab);

        return this;
    }

    public List<Tab> getTabs()
    {
        return this.tabs;
    }

    public Tab getActiveTab()
    {
        return this.activeTab;
    }

    public void onClose(Runnable onClose)
    {
        this.onClose = onClose;
    }

    /**
     * Builds the tab row, separator line, and selects the first non-empty tab.
     */
    public void setupTabs()
    {
        List<UIButton> tabButtons = new ArrayList<>();

        for (Tab tab : this.tabs)
        {
            UITabButton btn = new UITabButton(IKey.EMPTY, tab.tooltip, tab.icon, (b) -> this.setTab(tab));

            btn.setEnabled(!tab.actions.isEmpty());
            tab.button = btn;
            tabButtons.add(btn);
        }

        if (!tabButtons.isEmpty())
        {
            ((UITabButton) tabButtons.get(tabButtons.size() - 1)).noSeparator();
        }

        this.tabRow = UI.row(0, tabButtons.toArray(new UIButton[0]));
        this.separator = new UIElement()
        {
            @Override
            public void render(UIContext context)
            {
                context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), 0x44ffffff);
            }
        };

        this.tabRow.relative(this).w(1F).h(20).row(0).resize();
        this.separator.relative(this).xy(0, 20).w(1F).h(1);
        this.actions.relative(this).xy(0, 21).w(1F).h(1F, -21);

        this.add(this.tabRow, this.separator);

        Tab defaultTab = null;

        for (Tab tab : this.tabs)
        {
            if (!tab.actions.isEmpty())
            {
                defaultTab = tab;

                break;
            }
        }

        if (defaultTab == null && !this.tabs.isEmpty())
        {
            defaultTab = this.tabs.get(0);
        }

        if (defaultTab != null)
        {
            this.setTab(defaultTab);
        }
    }

    public void setTab(Tab targetTab)
    {
        this.activeTab = targetTab;

        for (Tab tab : this.tabs)
        {
            if (tab.button != null)
            {
                tab.button.setActive(tab == targetTab);
            }
        }

        this.actions.setList(new ArrayList<>(targetTab.actions));

        UIContext context = this.getContext();

        if (context != null)
        {
            this.w(this.calculateWidth(context));
            this.h(this.calculateHeight());
            this.bounds(context.menu.overlay, 5);
            this.resize();
        }
    }

    @Override
    public void setMouse(UIContext context)
    {
        int w = this.calculateWidth(context);
        int h = this.calculateHeight();

        this.xy(context.mouseX(), context.mouseY()).w(w).h(h).bounds(context.menu.overlay, 5);
        this.resize();
    }

    protected int calculateWidth(UIContext context)
    {
        int w = 120;

        for (Tab tab : this.tabs)
        {
            for (ContextAction action : tab.actions)
            {
                w = Math.max(w, action.getWidth(context.batcher.getFont()));
            }
        }

        return w % 4 == 0 ? w : w + (4 - w % 4);
    }

    protected int calculateHeight()
    {
        int count = this.activeTab != null ? this.activeTab.actions.size() : 1;

        count = Math.max(count, 1);

        return 21 + count * this.actions.scroll.scrollItemSize;
    }

    @Override
    public void removeFromParent()
    {
        if (this.onClose != null)
        {
            this.onClose.run();
        }

        super.removeFromParent();
    }
}

package mchorse.bbs_mod.ui.dashboard.panels.tabs;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.dashboard.panels.UIDataDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.ArrayList;
import java.util.List;

public class UIDataTabs extends UIElement
{
    public static final int TABS_HEIGHT_PX = 20;

    private static final int TAB_MIN_WIDTH = 85;
    private static final int TAB_MAX_WIDTH = 155;
    /** Inset before the first tab. The column resizer applies its own margin vertically, so
     * the spacing between tabs comes from each element's left margin instead. */
    private static final int LEFT_PAD = 8;
    private static final int TAB_GAP = 2;
    private static final int ADD_GAP = 4;

    public final UIDataDashboardPanel<?> panel;
    public final UIScrollView scroll;
    public final UIIcon add;
    private final ArrayList<UIDataTabElement> tabs = new ArrayList<>();

    public UIDataTabs(UIDataDashboardPanel<?> panel)
    {
        this.panel = panel;
        this.scroll = new UIScrollView(ScrollDirection.HORIZONTAL);
        this.scroll.scroll.scrollSpeed = 20;
        this.scroll.relative(this).x(LEFT_PAD).w(1F, -LEFT_PAD).h(TABS_HEIGHT_PX);
        this.scroll.column(0).scroll();
        this.scroll.scroll.noScrollbar();

        this.add = new UIIcon(Icons.ADD, (b) -> panel.addTab())
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                if (this.hover)
                {
                    UIDataTabElement.renderIdleGradient(context, this.area, false);
                }

                super.renderSkin(context);
            }
        };
        this.add.iconColor = UIDataTabElement.ICON_IDLE;
        this.add.hoverColor = Colors.WHITE;
        this.add.wh(TABS_HEIGHT_PX, TABS_HEIGHT_PX);
        this.add.marginLeft(ADD_GAP);

        this.add(new UIRenderable(this::renderBackground), this.scroll);
    }

    public void sync()
    {
        if (!this.panel.areTabsEnabled())
        {
            this.setVisible(false);
            return;
        }

        this.setVisible(this.panel.areTabsShown());

        double scrollPos = this.scroll.scroll.getScroll();

        /* One strip for the whole workspace, the same on every panel that shows it:
         * the workspace's home tabs first, then every data panel's project tabs in the
         * dashboard's registration order. Only the workspace owns a home. */
        List<UIDataDashboardPanel<?>> panels = this.getDataPanels();
        List<UIDataDashboardPanel<?>> owners = new ArrayList<>();
        List<DataTab> shown = new ArrayList<>();

        for (UIDataDashboardPanel<?> owner : panels)
        {
            if (!owner.isWorkspace())
            {
                continue;
            }

            for (DataTab tab : owner.tabs)
            {
                if (owner.isNewTab(tab))
                {
                    owners.add(owner);
                    shown.add(tab);
                }
            }
        }

        for (UIDataDashboardPanel<?> owner : panels)
        {
            for (DataTab tab : owner.tabs)
            {
                if (!owner.isNewTab(tab))
                {
                    owners.add(owner);
                    shown.add(tab);
                }
            }
        }

        int count = shown.size();

        while (this.tabs.size() < count)
        {
            this.tabs.add(new UIDataTabElement(this.panel, TABS_HEIGHT_PX));
        }

        while (this.tabs.size() > count)
        {
            UIDataTabElement removed = this.tabs.remove(this.tabs.size() - 1);
            removed.removeFromParent();
        }

        this.scroll.removeAll();

        FontRenderer font = Batcher2D.getDefaultTextRenderer();
        /* Off the Home label, so every panel's strip sizes its tabs identically */
        int baseMin = UIDataTabElement.measureWidth(font,
            owners.isEmpty() ? this.panel.getNewTabLabel() : owners.get(0).getNewTabLabel());

        baseMin = Math.max(TAB_MIN_WIDTH, Math.min(TAB_MAX_WIDTH, baseMin));

        for (int i = 0; i < count; i++)
        {
            UIDataDashboardPanel<?> owner = owners.get(i);
            DataTab tab = shown.get(i);
            IKey label = tab.dataId == null ? owner.getNewTabLabel() : IKey.raw(tab.dataId);
            int w = UIDataTabElement.measureWidth(font, label);

            w = Math.max(baseMin, Math.min(TAB_MAX_WIDTH, w));

            UIDataTabElement tabElement = this.tabs.get(i);

            tabElement.setTab(owner, tab, label, owner.getTabIcon(tab));
            tabElement.wh(w, TABS_HEIGHT_PX);
            tabElement.marginLeft(i == 0 ? 0 : TAB_GAP);
            this.scroll.add(tabElement);
        }

        this.scroll.add(this.add);

        this.scroll.resize();
        this.scroll.scroll.setScroll(scrollPos);
    }

    /** Every tab enabled data panel, in the dashboard's fixed registration order. */
    private List<UIDataDashboardPanel<?>> getDataPanels()
    {
        List<UIDataDashboardPanel<?>> panels = new ArrayList<>();

        for (UIDashboardPanel panel : this.panel.dashboard.getPanels().panels)
        {
            if (panel instanceof UIDataDashboardPanel<?> data && data.areTabsEnabled())
            {
                panels.add(data);
            }
        }

        return panels;
    }

    @Override
    public void resize()
    {
        this.sync();
        super.resize();
    }

    private void renderBackground(UIContext context)
    {
        context.batcher.box(this.area.x, this.area.y, this.area.ex(), this.area.ey(), BBSSettings.surfaceRecessed());
    }
}

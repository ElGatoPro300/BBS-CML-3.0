package mchorse.bbs_mod.collab.ui;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.behaviors.UIServerBehaviorsContentView;
import mchorse.bbs_mod.collab.commits.UICommitsContentView;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UITabStrip;
import mchorse.bbs_mod.ui.utils.ScrollDirection;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;

/**
 * Unified CML 3.0 Collaborative Hub window hosting coexisting tabs for Session/Presence/Co-op/Locks,
 * Commits & Branches, and Server Behaviors & Permissions without closing one panel to inspect another.
 */
public final class UICollabHubOverlayPanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int TOP_BAR_H = 24;
    private static final int GAP = 8;

    public enum Tab
    {
        SESSION,
        COMMITS,
        BEHAVIORS
    }

    private final UITabStrip tabs;
    private final UIElement statusArea;
    private final UICollabSessionView sessionView;
    private final UICommitsContentView commitsView;
    private final UIServerBehaviorsContentView behaviorsView;

    private Tab activeTab;

    public static UICollabHubOverlayPanel openOrFocus(UIContext context, UIDashboard dashboard, Tab tab, String filmId)
    {
        if (context == null || context.menu == null)
        {
            return null;
        }

        List<UICollabHubOverlayPanel> existing = context.menu.overlay.getChildren(UICollabHubOverlayPanel.class);

        if (!existing.isEmpty())
        {
            UICollabHubOverlayPanel hub = existing.get(0);

            if (filmId != null && !filmId.isEmpty())
            {
                hub.focusFilm(filmId);
            }

            hub.selectTab(tab);

            return hub;
        }

        UICollabHubOverlayPanel hub = new UICollabHubOverlayPanel(dashboard, tab, filmId);

        UIOverlay.addOverlay(context, hub, 0.88F, 0.84F);

        return hub;
    }

    public UICollabHubOverlayPanel(UIDashboard dashboard, Tab initialTab, String initialFilmId)
    {
        super(UIKeys.COLLAB_HUB_TITLE);

        this.resizable(620, 380);

        UIIcon refresh = new UIIcon(Icons.REFRESH, (b) -> this.refreshActiveTab());
        refresh.tooltip(UIKeys.COLLAB_BEHAVIORS_REFRESH, Direction.BOTTOM);
        this.icons.addBefore(this.close, refresh);
        this.icons.resize();

        UIElement topBar = new UIElement();
        topBar.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(TOP_BAR_H);

        this.tabs = this.buildTabStrip();
        this.tabs.relative(topBar).xy(0, 0).w(1F, -180).h(TOP_BAR_H);

        this.statusArea = new StatusPills();
        this.statusArea.relative(topBar).x(1F, -176).y(0).wh(176, TOP_BAR_H);

        topBar.add(this.tabs, this.statusArea);

        int bodyTop = PADDING + TOP_BAR_H + GAP;

        this.sessionView = new UICollabSessionView(dashboard);
        this.sessionView.relative(this.content).xy(PADDING, bodyTop).w(1F, -PADDING * 2).h(1F, -(bodyTop + PADDING));

        this.commitsView = new UICommitsContentView(initialFilmId);
        this.commitsView.relative(this.content).xy(PADDING, bodyTop).w(1F, -PADDING * 2).h(1F, -(bodyTop + PADDING));

        this.behaviorsView = new UIServerBehaviorsContentView(dashboard, this::close);
        this.behaviorsView.relative(this.content).xy(PADDING, bodyTop).w(1F, -PADDING * 2).h(1F, -(bodyTop + PADDING));

        this.content.add(topBar, this.sessionView, this.commitsView, this.behaviorsView);

        this.selectTab(initialTab == null ? Tab.SESSION : initialTab);
    }

    public void focusFilm(String filmId)
    {
        this.commitsView.focusFilm(filmId);
    }

    public void selectTab(Tab tab)
    {
        Tab target = tab == null ? Tab.SESSION : tab;

        this.activeTab = target;
        this.sessionView.setVisible(target == Tab.SESSION);
        this.commitsView.setVisible(target == Tab.COMMITS);
        this.behaviorsView.setVisible(target == Tab.BEHAVIORS);

        if (target == Tab.SESSION)
        {
            this.sessionView.refreshAll();
        }
        else if (target == Tab.COMMITS)
        {
            this.commitsView.requestAll();
        }
        else if (target == Tab.BEHAVIORS)
        {
            this.behaviorsView.requestRefresh(false);
        }

        this.resize();
    }

    private void refreshActiveTab()
    {
        if (this.activeTab == Tab.SESSION)
        {
            this.sessionView.refreshAll();
        }
        else if (this.activeTab == Tab.COMMITS)
        {
            this.commitsView.requestAll();
        }
        else if (this.activeTab == Tab.BEHAVIORS)
        {
            this.behaviorsView.requestRefresh(true);
        }
    }

    private UITabStrip buildTabStrip()
    {
        UITabStrip strip = new UITabStrip(ScrollDirection.HORIZONTAL);

        strip.addTab(this.createTabButton(Tab.SESSION, Icons.USER, UIKeys.COLLAB_HUB_TAB_SESSION));
        strip.addTab(this.createTabButton(Tab.COMMITS, Icons.GRAPH, UIKeys.COLLAB_HUB_TAB_COMMITS));
        strip.addTab(this.createTabButton(Tab.BEHAVIORS, Icons.GLOBE, UIKeys.COLLAB_HUB_TAB_BEHAVIORS));

        return strip;
    }

    private UIButton createTabButton(Tab tab, Icon icon, IKey label)
    {
        UIButton button = new UIButton(label, (b) -> this.selectTab(tab))
        {
            @Override
            protected void renderSkin(UIContext context)
            {
                boolean active = UICollabHubOverlayPanel.this.activeTab == tab;
                boolean hover = this.area.isInside(context);
                int primary = Colors.A100 | BBSSettings.primaryColor.get();
                int bg = active ? Colors.setA(primary, 0.34F) : (hover ? 0x2cffffff : 0x1c000000);

                this.area.render(context.batcher, bg);

                if (active)
                {
                    context.batcher.box(this.area.x, this.area.ey() - 2, this.area.ex(), this.area.ey(), primary);
                }

                FontRenderer font = context.batcher.getFont();
                String text = this.label.get();
                int totalW = 16 + 4 + font.getWidth(text);
                int startX = this.area.mx() - totalW / 2;

                context.batcher.icon(icon, active ? Colors.WHITE : Colors.LIGHTEST_GRAY, startX, this.area.my() - 8);
                context.batcher.textShadow(text, startX + 20, this.area.my() - font.getHeight() / 2, active ? Colors.WHITE : Colors.LIGHTER_GRAY);
            }
        };

        button.h(TOP_BAR_H);

        return button;
    }

    private static final class StatusPills extends UIElement
    {
        @Override
        public void render(UIContext context)
        {
            FontRenderer font = context.batcher.getFont();
            String role = UICollabChrome.roleLabel();
            String conn = UICollabChrome.connectionStatusLabel();
            int roleW = font.getWidth(role) + 12;
            int connW = font.getWidth(conn) + 12;
            int y = this.area.my() - 7;

            int roleX = this.area.ex() - roleW;
            int connX = roleX - connW - 4;

            UICollabChrome.renderPill(context, connX, y, conn, UICollabChrome.connectionStatusColor());
            UICollabChrome.renderPill(context, roleX, y, role, UICollabChrome.roleColor());
        }
    }
}

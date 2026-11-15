package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.UUID;

/**
 * Dashboard panel presenting server audit logs (edits, downloads, uploads),
 * per-player {@code /bbsop} privilege controls, and target jump navigation.
 */
public class UIServerBehaviorsPanel extends UIDashboardPanel
{
    private static final int BAR_HEIGHT = 20;
    private static final int MARGIN = 8;
    private static final long POLL_INTERVAL_MS = 3000L;

    public final UIElement bar;
    public final UITextbox search;
    public final UIIcon sortButton;
    public final UIIcon refreshButton;
    public final UIPlayerBehaviorList playerList;
    public final UIBehaviorList behaviorList;
    public final UIBehaviorInfo infoPane;
    public final UISplitter playerSplitter;
    public final UISplitter detailsSplitter;

    private final UIElement content;
    private final UIElement rightPane;

    private BehaviorSort sort = BehaviorSort.TIME;
    private long lastObservedUpdateMs = -1L;
    private long lastPollMs = 0L;
    private UUID selectedPlayerId;
    private boolean allPlayersSelected = true;

    public UIServerBehaviorsPanel(UIDashboard dashboard)
    {
        super(dashboard);

        this.search = new UITextbox(120, (text) -> this.refreshEntries()).placeholder(UIKeys.COLLAB_BEHAVIORS_SEARCH);
        this.sortButton = new UIIcon(this.sort.icon, (b) -> this.toggleSort());
        this.sortButton.tooltip(this.sort.label, Direction.BOTTOM);
        this.refreshButton = new UIIcon(Icons.REFRESH, (b) ->
        {
            CollabBehaviorClient.requestRefresh(true);
            this.lastPollMs = System.currentTimeMillis();
        });
        this.refreshButton.tooltip(UIKeys.COLLAB_BEHAVIORS_REFRESH, Direction.BOTTOM);

        this.bar = new UIElement();
        this.bar.relative(this).x(MARGIN).y(MARGIN).w(1F, -MARGIN * 2).h(BAR_HEIGHT).row(4).height(BAR_HEIGHT);
        this.search.h(BAR_HEIGHT);
        this.sortButton.wh(BAR_HEIGHT, BAR_HEIGHT);
        this.refreshButton.wh(BAR_HEIGHT, BAR_HEIGHT);
        this.bar.add(this.search, this.sortButton, this.refreshButton);

        this.playerList = new UIPlayerBehaviorList((selected) ->
        {
            PlayerRecord first = selected.isEmpty() ? null : selected.get(0);

            if (first == null || first.id == null)
            {
                this.selectedPlayerId = null;
                this.allPlayersSelected = true;
            }
            else if (!first.groupHeader)
            {
                this.selectedPlayerId = first.id;
                this.allPlayersSelected = false;
            }

            this.refreshEntries();
        }, () -> CollabBehaviorClient.requestRefresh(false));

        this.infoPane = new UIBehaviorInfo(dashboard);
        this.behaviorList = new UIBehaviorList((selected) ->
        {
            this.infoPane.setEntry(selected.isEmpty() ? null : selected.get(0));
        });

        this.rightPane = new UIElement();
        this.detailsSplitter = new UISplitter(this.behaviorList, this.infoPane, false, 0.58F)
            .minFirst(140)
            .minSecond(140)
            .thickness(4)
            .key("behaviors.details", this.rightPane);
        this.rightPane.add(this.behaviorList, this.detailsSplitter, this.infoPane);

        this.content = new UIElement();
        this.content.relative(this).x(MARGIN).y(MARGIN + BAR_HEIGHT + 6).w(1F, -MARGIN * 2).h(1F, -(MARGIN * 2 + BAR_HEIGHT + 6));

        this.playerSplitter = new UISplitter(this.playerList, this.rightPane, false, 0.24F)
            .minFirst(120)
            .minSecond(220)
            .thickness(4)
            .key("behaviors.players", this.content);
        this.content.add(this.playerList, this.playerSplitter, this.rightPane);

        this.add(this.bar, this.content);
    }

    @Override
    public void appear()
    {
        super.appear();

        this.lastObservedUpdateMs = -1L;
        CollabBehaviorClient.requestRefresh(true);
        this.lastPollMs = System.currentTimeMillis();
        this.syncFromClient();
    }

    @Override
    public void resize()
    {
        super.resize();

        this.layoutSplitters();
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();

        if (now - this.lastPollMs >= POLL_INTERVAL_MS)
        {
            CollabBehaviorClient.requestRefresh(false);
            this.lastPollMs = now;
        }

        if (CollabBehaviorClient.getLastUpdatedMs() != this.lastObservedUpdateMs)
        {
            this.syncFromClient();
        }

        this.layoutSplitters();
        super.render(context);

        if (!CollabBehaviorClient.isManager() && CollabBehaviorClient.getEntries().isEmpty() && CollabBehaviorClient.getPlayers().isEmpty())
        {
            FontRenderer font = context.batcher.getFont();
            String msg = UIKeys.COLLAB_BEHAVIORS_NO_PERMISSION.get();
            int textW = font.getWidth(msg);

            context.batcher.textShadow(msg, this.area.x + (this.area.w - textW) / 2, this.area.y + this.area.h / 2 - font.getHeight() / 2, Colors.LIGHTEST_GRAY);
        }
    }

    private void layoutSplitters()
    {
        int w = this.content.area.w;
        int h = this.content.area.h;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        this.playerSplitter.layout(0, 0, w, h);
        this.playerList.resize();
        this.playerSplitter.resize();
        this.rightPane.resize();

        int rw = this.rightPane.area.w;
        int rh = this.rightPane.area.h;

        if (rw > 0 && rh > 0)
        {
            this.detailsSplitter.layout(0, 0, rw, rh);
            this.behaviorList.resize();
            this.detailsSplitter.resize();
            this.infoPane.resize();
        }
    }

    private void toggleSort()
    {
        this.sort = this.sort == BehaviorSort.TIME ? BehaviorSort.BEHAVIOR : BehaviorSort.TIME;
        this.sortButton.both(this.sort.icon);
        this.sortButton.tooltip(this.sort.label, Direction.BOTTOM);
        this.refreshEntries();
    }

    private void syncFromClient()
    {
        this.lastObservedUpdateMs = CollabBehaviorClient.getLastUpdatedMs();
        this.playerList.rebuild(CollabBehaviorClient.getPlayers(), this.selectedPlayerId, this.allPlayersSelected);
        this.refreshEntries();
    }

    private void refreshEntries()
    {
        BehaviorEntry selected = this.behaviorList.getCurrentFirst();
        long previousId = selected != null ? selected.id : -1L;

        this.behaviorList.setEntries(
            CollabBehaviorClient.getEntries(),
            this.allPlayersSelected ? null : this.selectedPlayerId,
            this.search.getText(),
            this.sort,
            previousId
        );
        this.infoPane.setEntry(this.behaviorList.getCurrentFirst());
    }
}

package mchorse.bbs_mod.collab.behaviors;

import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UISplitter;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.UUID;

/**
 * Reusable server behavior log and per-player {@code /bbsop} permissions view shared by
 * {@link UIServerBehaviorsOverlayPanel} and the unified Collaborative Hub.
 */
public final class UIServerBehaviorsContentView extends UIElement
{
    private static final int BAR_HEIGHT = 20;
    private static final int GAP = 6;
    private static final long POLL_INTERVAL_MS = 3000L;

    public final UITextbox search;
    public final UIIcon sortButton;
    public final UIPlayerBehaviorList playerList;
    public final UIBehaviorList behaviorList;
    public final UIBehaviorInfo infoPane;
    public final UISplitter playerSplitter;
    public final UISplitter detailsSplitter;

    private final UIElement bar;
    private final UIElement splitArea;
    private final UIElement rightPane;

    private BehaviorSort sort = BehaviorSort.TIME;
    private long lastObservedUpdateMs = -1L;
    private long lastPollMs;
    private UUID selectedPlayerId;
    private boolean allPlayersSelected = true;
    private int lastSplitW = -1;
    private int lastSplitH = -1;
    private int lastRightW = -1;
    private int lastRightH = -1;

    public UIServerBehaviorsContentView(UIDashboard dashboard, Runnable onClose)
    {
        super();

        this.bar = new UIElement();
        this.bar.relative(this).xy(0, 0).w(1F).h(BAR_HEIGHT);

        this.search = new UITextbox(120, (text) -> this.refreshEntries()).placeholder(UIKeys.COLLAB_BEHAVIORS_SEARCH);
        this.search.relative(this.bar).xy(0, 0).w(1F, -(BAR_HEIGHT + 4)).h(BAR_HEIGHT);

        this.sortButton = new UIIcon(this.sort.icon, (b) -> this.toggleSort());
        this.sortButton.tooltip(this.sort.label, Direction.BOTTOM);
        this.sortButton.relative(this.bar).x(1F, -BAR_HEIGHT).y(0).wh(BAR_HEIGHT, BAR_HEIGHT);
        this.bar.add(this.search, this.sortButton);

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
        }, () -> this.requestRefresh(false));

        this.infoPane = new UIBehaviorInfo(dashboard, onClose);
        this.behaviorList = new UIBehaviorList((selected) ->
        {
            this.infoPane.setEntry(selected.isEmpty() ? null : selected.get(0));
        });

        this.rightPane = new UIElement();
        this.detailsSplitter = new UISplitter(this.behaviorList, this.infoPane, false, 0.56F)
            .minFirst(160)
            .minSecond(160)
            .thickness(GAP)
            .key("behaviors.details", this.rightPane);
        this.rightPane.add(this.behaviorList, this.detailsSplitter, this.infoPane);

        this.splitArea = new UIElement();
        this.splitArea.relative(this).xy(0, BAR_HEIGHT + GAP).w(1F).h(1F, -(BAR_HEIGHT + GAP));

        this.playerSplitter = new UISplitter(this.playerList, this.rightPane, false, 0.24F)
            .minFirst(130)
            .minSecond(280)
            .thickness(GAP)
            .key("behaviors.players", this.splitArea);
        this.splitArea.add(this.playerList, this.playerSplitter, this.rightPane);

        this.add(this.bar, this.splitArea);

        this.requestRefresh(true);
        this.syncFromClient();
    }

    public void requestRefresh(boolean full)
    {
        if (UICollabChrome.isCollabConnected())
        {
            CollabBehaviorClient.requestRefresh(full);
        }

        this.lastPollMs = System.currentTimeMillis();
    }

    @Override
    public void resize()
    {
        super.resize();
        this.layoutSplitters(true);
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();

        if (UICollabChrome.isCollabConnected() && now - this.lastPollMs >= POLL_INTERVAL_MS)
        {
            CollabBehaviorClient.requestRefresh(false);
            this.lastPollMs = now;
        }

        if (CollabBehaviorClient.getLastUpdatedMs() != this.lastObservedUpdateMs)
        {
            this.syncFromClient();
        }

        this.layoutSplitters(false);

        UICollabChrome.renderPane(context, this.playerList.area);
        UICollabChrome.renderPane(context, this.behaviorList.area);
        UICollabChrome.renderPane(context, this.infoPane.area);

        super.render(context);

        if (!UICollabChrome.isCollabConnected() && CollabBehaviorClient.getEntries().isEmpty() && CollabBehaviorClient.getPlayers().isEmpty())
        {
            this.renderCenterNotice(context, UIKeys.COLLAB_HUB_OFFLINE_BEHAVIORS.get());
        }
        else if (!CollabBehaviorClient.isManager() && CollabBehaviorClient.getEntries().isEmpty() && CollabBehaviorClient.getPlayers().isEmpty())
        {
            this.renderCenterNotice(context, UIKeys.COLLAB_BEHAVIORS_NO_PERMISSION.get());
        }
    }

    private void renderCenterNotice(UIContext context, String raw)
    {
        FontRenderer font = context.batcher.getFont();
        String msg = font.limitToWidth(raw, Math.max(80, this.splitArea.area.w - 32));
        int textW = font.getWidth(msg);

        context.batcher.textShadow(msg, this.splitArea.area.mx() - textW / 2, this.splitArea.area.my() - font.getHeight() / 2, Colors.LIGHTER_GRAY);
    }

    private void layoutSplitters(boolean force)
    {
        int w = this.splitArea.area.w;
        int h = this.splitArea.area.h;

        if (w <= 0 || h <= 0)
        {
            return;
        }

        boolean outerChanged = force || w != this.lastSplitW || h != this.lastSplitH;

        if (outerChanged)
        {
            this.lastSplitW = w;
            this.lastSplitH = h;
            this.playerSplitter.layout(0, 0, w, h);
            this.playerList.resize();
            this.playerSplitter.resize();
            this.rightPane.resize();
        }

        int rw = this.rightPane.area.w;
        int rh = this.rightPane.area.h;

        if (rw > 0 && rh > 0 && (outerChanged || rw != this.lastRightW || rh != this.lastRightH))
        {
            this.lastRightW = rw;
            this.lastRightH = rh;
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

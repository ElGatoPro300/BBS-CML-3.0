package mchorse.bbs_mod.collab.ui;

import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.collab.coop.CoopSessionClient.Room;
import mchorse.bbs_mod.collab.coop.UICoopInvitePanel;
import mchorse.bbs_mod.collab.locks.AssetLock;
import mchorse.bbs_mod.collab.locks.AssetLockClient;
import mchorse.bbs_mod.collab.locks.AssetLockMode;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetLockUi;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.platform.Players;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Direction;
import mchorse.bbs_mod.utils.colors.Colors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Unified Session, Presence, Co-op, and Asset Locks overview tab hosted inside
 * {@link UICollabHubOverlayPanel}. Works gracefully in singleplayer with a clear local-mode state.
 */
public final class UICollabSessionView extends UIElement
{
    private static final int GAP = 8;
    private static final int COOP_CARD_H = 104;
    private static final int PLAYER_ROW_H = 32;
    private static final int LOCK_ROW_H = 30;
    private static final long REFRESH_MS = 1000L;

    private final UIDashboard dashboard;
    private final UIScrollView presenceScroll;
    private final UILabel presenceEmpty;
    private final UIElement coopCard;
    private final UILabel coopStatusLabel;
    private final UIButton coopPrimaryButton;
    private final UIButton coopCancelButton;
    private final UIScrollView locksScroll;
    private final UILabel locksEmpty;

    private long lastRefreshMs;

    public UICollabSessionView(UIDashboard dashboard)
    {
        super();

        this.dashboard = dashboard;

        UIElement leftPane = new UIElement();
        leftPane.relative(this).xy(0, 0).w(0.5F, -GAP / 2).h(1F);

        UIElement rightPane = new UIElement();
        rightPane.relative(this).x(0.5F, GAP / 2).y(0).w(0.5F, -GAP / 2).h(1F);

        /* Left pane: Online collaborators & open films */
        UILabel presenceHeader = UI.label(UIKeys.COLLAB_HUB_PRESENCE_TITLE).color(Colors.LIGHTER_GRAY);
        presenceHeader.relative(leftPane).xy(2, 0).w(1F, -4).h(14);

        this.presenceScroll = new UIScrollView();
        this.presenceScroll.column(3).vertical().stretch().scroll().padding(5);
        this.presenceScroll.relative(leftPane).xy(0, 16).w(1F).h(1F, -16);

        this.presenceEmpty = UI.label(IKey.EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.presenceEmpty.relative(this.presenceScroll).xy(10, 0).w(1F, -20).h(1F);

        leftPane.add(presenceHeader, this.presenceScroll, this.presenceEmpty);

        /* Right pane top: Co-op & session card */
        UILabel coopHeader = UI.label(UIKeys.COLLAB_HUB_COOP_TITLE).color(Colors.LIGHTER_GRAY);
        coopHeader.relative(rightPane).xy(2, 0).w(1F, -4).h(14);

        this.coopCard = new UIElement();
        this.coopCard.relative(rightPane).xy(0, 16).w(1F).h(COOP_CARD_H);

        this.coopStatusLabel = UI.label(IKey.EMPTY).color(Colors.LIGHTER_GRAY);
        this.coopStatusLabel.relative(this.coopCard).xy(8, 10).w(1F, -16).h(48);

        this.coopPrimaryButton = new UIButton(UIKeys.COLLAB_COOP_MENU_REQUEST, (b) -> this.onCoopPrimary());
        this.coopCancelButton = new UIButton(UIKeys.COLLAB_COOP_MENU_DISBAND, (b) -> this.onCoopCancel());

        UIElement coopButtons = UI.row(6, this.coopPrimaryButton, this.coopCancelButton);
        coopButtons.relative(this.coopCard).x(8).y(1F, -28).w(1F, -16).h(22);

        this.coopCard.add(this.coopStatusLabel, coopButtons);

        /* Right pane bottom: Active asset locks */
        int locksTop = 16 + COOP_CARD_H + GAP;
        UILabel locksHeader = UI.label(UIKeys.COLLAB_HUB_LOCKS_TITLE).color(Colors.LIGHTER_GRAY);
        locksHeader.relative(rightPane).xy(2, locksTop).w(1F, -4).h(14);

        this.locksScroll = new UIScrollView();
        this.locksScroll.column(3).vertical().stretch().scroll().padding(5);
        this.locksScroll.relative(rightPane).xy(0, locksTop + 16).w(1F).h(1F, -(locksTop + 16));

        this.locksEmpty = UI.label(UIKeys.COLLAB_HUB_LOCKS_EMPTY).labelAnchor(0.5F, 0.5F).color(Colors.LIGHTEST_GRAY);
        this.locksEmpty.relative(this.locksScroll).xy(10, 0).w(1F, -20).h(1F);

        rightPane.add(coopHeader, this.coopCard, locksHeader, this.locksScroll, this.locksEmpty);

        this.add(leftPane, rightPane);
        this.refreshAll();
    }

    public void refreshAll()
    {
        this.lastRefreshMs = System.currentTimeMillis();
        this.rebuildPresence();
        this.updateCoopCard();
        this.rebuildLocks();
    }

    @Override
    public void render(UIContext context)
    {
        long now = System.currentTimeMillis();

        if (now - this.lastRefreshMs >= REFRESH_MS)
        {
            this.refreshAll();
        }

        UICollabChrome.renderPane(context, this.presenceScroll.area);
        UICollabChrome.renderPane(context, this.coopCard.area);
        UICollabChrome.renderPane(context, this.locksScroll.area);

        super.render(context);
    }

    private void rebuildPresence()
    {
        this.presenceScroll.removeAll();

        Minecraft mc = Minecraft.getInstance();
        UUID self = mc == null || mc.player == null ? null : mc.player.getUUID();
        Map<UUID, String> openFilms = CollabPresenceClient.getFilmSelections();
        List<PresenceItem> items = new ArrayList<>();

        if (mc != null && mc.getConnection() != null)
        {
            for (PlayerInfo entry : mc.getConnection().getOnlinePlayers())
            {
                if (entry.getProfile() == null)
                {
                    continue;
                }

                UUID id = Players.id(entry.getProfile());
                String name = Players.name(entry.getProfile());

                if (id == null || name == null || name.isEmpty())
                {
                    continue;
                }

                boolean isSelf = id.equals(self);
                String film = openFilms.getOrDefault(id, "");

                if (isSelf && film.isEmpty())
                {
                    Film active = this.activeFilm();

                    if (active != null)
                    {
                        film = active.getId();
                    }
                }

                items.add(new PresenceItem(id, name, isSelf, film));
            }
        }

        items.sort((a, b) ->
        {
            if (a.self != b.self)
            {
                return a.self ? -1 : 1;
            }

            return a.name.compareToIgnoreCase(b.name);
        });

        for (PresenceItem item : items)
        {
            this.presenceScroll.add(new PresenceRow(item));
        }

        boolean empty = items.isEmpty();

        this.presenceEmpty.setVisible(empty);
        this.presenceEmpty.label = UICollabChrome.isCollabConnected()
            ? UIKeys.COLLAB_HUB_PRESENCE_EMPTY
            : UIKeys.COLLAB_HUB_OFFLINE_SESSION;
        this.presenceScroll.resize();
    }

    private void updateCoopCard()
    {
        Room room = CoopSessionClient.room;
        Minecraft mc = Minecraft.getInstance();
        UUID self = mc == null || mc.player == null ? null : mc.player.getUUID();

        if (!UICollabChrome.isCollabConnected())
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_OFFLINE_COOP;
            this.coopPrimaryButton.label = UIKeys.COLLAB_COOP_MENU_REQUEST;
            this.coopPrimaryButton.setEnabled(false);
            this.coopCancelButton.setVisible(false);

            return;
        }

        if (room != null)
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_COOP_ACTIVE.format(room.filmId, room.members.size());
            this.coopPrimaryButton.label = UIKeys.COLLAB_HUB_COOP_OPEN_ROOM;
            this.coopPrimaryButton.setEnabled(true);

            boolean isHost = self != null && self.equals(room.host);

            this.coopCancelButton.setVisible(isHost);
            this.coopCancelButton.setEnabled(isHost);

            return;
        }

        Film film = this.activeFilm();
        boolean enoughReplays = film != null && film.replays.getList().size() >= 2;
        boolean canInvite = BbsOpClientState.canInviteCoop() && enoughReplays;

        this.coopPrimaryButton.label = UIKeys.COLLAB_COOP_MENU_REQUEST;
        this.coopPrimaryButton.setEnabled(canInvite);
        this.coopCancelButton.setVisible(false);

        if (!BbsOpClientState.canInviteCoop())
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_COOP_NO_PERMISSION;
        }
        else if (film == null)
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_COOP_OPEN_FILM;
        }
        else if (!enoughReplays)
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_COOP_NEED_REPLAYS;
        }
        else
        {
            this.coopStatusLabel.label = UIKeys.COLLAB_HUB_COOP_READY.format(film.getId());
        }
    }

    private void rebuildLocks()
    {
        this.locksScroll.removeAll();

        List<AssetLock> locks = AssetLockClient.getAllLocks();

        for (AssetLock lock : locks)
        {
            this.locksScroll.add(new LockRow(lock));
        }

        this.locksEmpty.setVisible(locks.isEmpty());
        this.locksEmpty.label = UICollabChrome.isCollabConnected()
            ? UIKeys.COLLAB_HUB_LOCKS_EMPTY
            : UIKeys.COLLAB_HUB_OFFLINE_LOCKS;
        this.locksScroll.resize();
    }

    private Film activeFilm()
    {
        if (this.dashboard != null && this.dashboard.getPanels().panel instanceof UIFilmPanel filmPanel)
        {
            return filmPanel.getData();
        }

        return null;
    }

    private void onCoopPrimary()
    {
        if (CoopSessionClient.room != null)
        {
            CoopSessionClient.openRoomScreen();

            return;
        }

        Film film = this.activeFilm();

        if (film != null && BbsOpClientState.canInviteCoop() && film.replays.getList().size() >= 2)
        {
            UIOverlay.addOverlay(this.getContext(), new UICoopInvitePanel(film.getId()), 360, 320);
        }
    }

    private void onCoopCancel()
    {
        Room room = CoopSessionClient.room;

        if (room != null)
        {
            CollabCoopClientNetwork.sendCancel(room.id);
            this.refreshAll();
        }
    }

    private record PresenceItem(UUID id, String name, boolean self, String filmId)
    {}

    private static final class PresenceRow extends UIElement
    {
        private final PresenceItem item;

        private PresenceRow(PresenceItem item)
        {
            this.item = item;
            this.h(PLAYER_ROW_H);
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0x1c000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

            int accent = 0xff000000 | CollabPresenceClient.getPlayerColor(this.item.id);

            context.batcher.box(this.area.x, this.area.y, this.area.x + 3, this.area.ey(), accent);

            int faceX = this.area.x + 8;
            int faceY = this.area.my() - 8;

            UIPlayerFaceRenderer.draw(context.batcher, this.item.name, this.item.id, faceX, faceY, 16);

            FontRenderer font = context.batcher.getFont();
            int textX = faceX + 22;
            int maxW = Math.max(24, this.area.ex() - textX - 8);
            String title = this.item.self
                ? UIKeys.COLLAB_HUB_PLAYER_YOU.format(this.item.name).get()
                : this.item.name;
            String sub = this.item.filmId.isEmpty()
                ? UIKeys.COLLAB_HUB_PLAYER_IDLE.get()
                : UIKeys.COLLAB_HUB_PLAYER_EDITING.format(this.item.filmId).get();

            context.batcher.textShadow(font.limitToWidth(title, maxW), textX, this.area.y + 4, Colors.WHITE);
            context.batcher.textShadow(font.limitToWidth(sub, maxW), textX, this.area.y + 17, this.item.filmId.isEmpty() ? Colors.GRAY : Colors.LIGHTER_GRAY);
        }
    }

    private final class LockRow extends UIElement
    {
        private final AssetLock lock;

        private LockRow(AssetLock lock)
        {
            this.lock = lock;
            this.h(LOCK_ROW_H);

            if (AssetLockClient.canManage())
            {
                UIIcon unlock = new UIIcon(Icons.CLOSE, (b) ->
                {
                    AssetLockUi.apply(this.lock.type, this.lock.assetId, null, null);
                    UICollabSessionView.this.rebuildLocks();
                });
                unlock.tooltip(UIKeys.COLLAB_HUB_LOCKS_UNLOCK, Direction.LEFT);
                unlock.relative(this).x(1F, -22).y(5).wh(20, 20);
                this.add(unlock);
            }
        }

        @Override
        public void render(UIContext context)
        {
            this.area.render(context.batcher, 0x1c000000);
            context.batcher.outline(this.area.x, this.area.y, this.area.ex(), this.area.ey(), Colors.A25);

            FontRenderer font = context.batcher.getFont();
            int rightReserve = AssetLockClient.canManage() ? 26 : 8;
            String typeBadge = this.typeLabel(this.lock.type);
            int badgeW = UICollabChrome.renderPill(context, this.area.x + 6, this.area.my() - 7, typeBadge, UICollabChrome.WARN_COLOR);

            int textX = this.area.x + 12 + badgeW;
            int maxW = Math.max(24, this.area.ex() - textX - rightReserve);
            String sub = this.modeLabel(this.lock.mode)
                + (this.lock.ownerName == null || this.lock.ownerName.isEmpty() ? "" : " · " + this.lock.ownerName);

            context.batcher.textShadow(font.limitToWidth(this.lock.assetId, maxW), textX, this.area.y + 4, Colors.WHITE);
            context.batcher.textShadow(font.limitToWidth(sub, maxW), textX, this.area.y + 16, Colors.LIGHTEST_GRAY);

            super.render(context);
        }

        private String typeLabel(AssetLockType type)
        {
            if (type == AssetLockType.FILM)
            {
                return UIKeys.COLLAB_HUB_LOCK_TYPE_FILM.get();
            }

            if (type == AssetLockType.MODEL)
            {
                return UIKeys.COLLAB_HUB_LOCK_TYPE_MODEL.get();
            }

            return UIKeys.COLLAB_HUB_LOCK_TYPE_BLOCK.get();
        }

        private String modeLabel(AssetLockMode mode)
        {
            if (mode == AssetLockMode.WHITELIST)
            {
                return UIKeys.COLLAB_LOCKS_MODEL_BLOCK_WHITELIST.get();
            }

            if (mode == AssetLockMode.BLACKLIST)
            {
                return UIKeys.COLLAB_LOCKS_MODEL_BLOCK_BLACKLIST.get();
            }

            return UIKeys.COLLAB_HUB_LOCK_MODE_ALL.get();
        }
    }
}

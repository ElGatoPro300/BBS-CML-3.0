package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.locks.UIPlayerFaceRenderer;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.PlayerListEntry;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Multi-select online player picker for initiating a cooperative recording session.
 * Flushes and commits dirty local edits first so newly added replays exist on the branch
 * before the server validates slot counts.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public class UICoopInvitePanel extends UIOverlayPanel
{
    private static final int ROW = 22;

    private final String filmId;
    private final Set<UUID> selected = new LinkedHashSet<>();
    private final PlayerList list;
    private final UIButton invite;

    public UICoopInvitePanel(String filmId)
    {
        super(UIKeys.COLLAB_COOP_INVITE_TITLE);

        this.filmId = filmId;

        this.list = new PlayerList();
        this.list.relative(this.content).xy(0, 0).w(1F).h(1F, -26);

        this.invite = this.createInviteButton();

        UIElement buttons = UI.row(4, this.invite, this.createCancelButton());

        buttons.relative(this.content).x(0).y(1F, -24).w(1F).h(22);

        this.content.add(this.list, buttons);
        this.list.refresh();
    }

    private UIButton createInviteButton()
    {
        UIButton button = new UIButton(UIKeys.COLLAB_COOP_INVITE_SEND, (b) -> this.send());

        button.setEnabled(false);

        return button;
    }

    private UIButton createCancelButton()
    {
        return new UIButton(UIKeys.COLLAB_COOP_INVITE_CANCEL, (b) -> this.close());
    }

    private void send()
    {
        if (CollabFilmClientNetwork.isConnected() && CollabEditSyncQueue.hasDirtyEdits())
        {
            Film film = CommitUi.liveFilm(this.filmId);

            if (film != null)
            {
                CollabCommitClientNetwork.sendCommitCreate(this.filmId, "\u0001coop", CollabFilmCache.getFilmBranch(this.filmId), film);
                CollabEditSyncQueue.markCommitted();
            }
        }

        CollabCoopClientNetwork.sendInvite(this.filmId, new ArrayList<>(this.selected));
        this.close();
    }

    private void updateInviteEnabled()
    {
        this.invite.setEnabled(!this.selected.isEmpty());
    }

    private class PlayerList extends UIScrollView
    {
        PlayerList()
        {
            super();

            this.column(0).vertical().stretch().scroll();
        }

        void refresh()
        {
            this.removeAll();
            UICoopInvitePanel.this.selected.clear();

            MinecraftClient mc = MinecraftClient.getInstance();
            UUID self = mc.player == null ? null : mc.player.getUuid();
            List<OnlinePlayer> players = new ArrayList<>();

            if (mc.getNetworkHandler() != null)
            {
                for (PlayerListEntry entry : mc.getNetworkHandler().getPlayerList())
                {
                    UUID id = entry.getProfile() == null ? null : entry.getProfile().getId();
                    String name = entry.getProfile() == null ? null : entry.getProfile().getName();

                    if (id == null || name == null || name.isEmpty() || id.equals(self))
                    {
                        continue;
                    }

                    players.add(new OnlinePlayer(id, name));
                }
            }

            players.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

            if (players.isEmpty())
            {
                this.add(new EmptyRow());
            }

            for (OnlinePlayer player : players)
            {
                this.add(new PlayerRow(player));
            }

            this.resize();
        }
    }

    private static final class OnlinePlayer
    {
        private final UUID id;
        private final String name;

        OnlinePlayer(UUID id, String name)
        {
            this.id = id;
            this.name = name;
        }
    }

    private class EmptyRow extends UIElement
    {
        public EmptyRow()
        {
            this.h(20);
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            context.batcher.text(UIKeys.COLLAB_COOP_INVITE_EMPTY.get(), this.area.x + 4, this.area.y + 6, Colors.GRAY, false);
        }
    }

    private class PlayerRow extends UIElement
    {
        private final OnlinePlayer player;

        public PlayerRow(OnlinePlayer player)
        {
            this.player = player;
            this.h(ROW);
        }

        private boolean isSelected()
        {
            return UICoopInvitePanel.this.selected.contains(this.player.id);
        }

        @Override
        public boolean subMouseClicked(UIContext context)
        {
            if (this.area.isInside(context) && context.mouseButton == 0)
            {
                if (UICoopInvitePanel.this.selected.contains(this.player.id))
                {
                    UICoopInvitePanel.this.selected.remove(this.player.id);
                }
                else
                {
                    UICoopInvitePanel.this.selected.add(this.player.id);
                }

                UICoopInvitePanel.this.updateInviteEnabled();

                return true;
            }

            return super.subMouseClicked(context);
        }

        @Override
        public void render(UIContext context)
        {
            super.render(context);

            Batcher2D batcher = context.batcher;
            boolean hover = this.area.isInside(context);
            boolean selected = this.isSelected();
            int primary = 0xFF000000 | BBSSettings.primaryColor.get();

            if (selected)
            {
                this.area.render(batcher, (primary & 0xFFFFFF) | 0x50000000);
            }
            else if (hover)
            {
                this.area.render(batcher, Colors.A25 | Colors.WHITE);
            }

            int faceY = this.area.y + (this.area.h - 16) / 2;

            UIPlayerFaceRenderer.draw(batcher, this.player.name, this.player.id, this.area.x + 4, faceY, 16);
            batcher.text(this.player.name, this.area.x + 26, this.area.y + (this.area.h - batcher.getFont().getHeight()) / 2 + 1,
                selected ? Colors.WHITE : Colors.LIGHTEST_GRAY, false);

            if (selected)
            {
                batcher.icon(Icons.ADD, primary, this.area.ex() - 16, this.area.y + (this.area.h - 16) / 2);
            }
        }
    }
}

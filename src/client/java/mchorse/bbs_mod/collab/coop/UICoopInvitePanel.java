package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.network.CollabCommitClientNetwork;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.ui.UICollabChrome;
import mchorse.bbs_mod.collab.ui.UICollabPlayerPicker;
import mchorse.bbs_mod.collab.utils.CollabPlayerCatalog.Entry;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.platform.Players;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIWindowOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * CML 3.0 window overlay for selecting online teammates to invite into a cooperative
 * recording session. Flushes dirty local edits first so newly added replays exist on the
 * server branch before slot counts are validated.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public class UICoopInvitePanel extends UIWindowOverlayPanel
{
    private static final int PADDING = 8;
    private static final int HEADER_H = 24;
    private static final int FOOTER_H = 22;

    private final String filmId;
    private final UIElement headerStrip;
    private final UICollabPlayerPicker picker;
    private final UIButton invite;

    public UICoopInvitePanel(String filmId)
    {
        super(UIKeys.COLLAB_COOP_INVITE_TITLE);

        this.resizable(320, 280);
        this.filmId = filmId == null ? "" : filmId;

        this.headerStrip = new UIElement();
        this.headerStrip.relative(this.content).xy(PADDING, PADDING).w(1F, -PADDING * 2).h(HEADER_H);

        UILabel filmLabel = UI.label(UIKeys.COLLAB_COOP_ROOM_FILM.format(this.filmId)).labelAnchor(0F, 0.5F).color(Colors.WHITE);
        filmLabel.relative(this.headerStrip).xy(8, 0).w(1F, -16).h(1F);
        this.headerStrip.add(filmLabel);

        this.invite = new UIButton(UIKeys.COLLAB_COOP_INVITE_SEND, (b) -> this.send());
        this.invite.setEnabled(false);

        UIButton cancel = new UIButton(UIKeys.COLLAB_COOP_INVITE_CANCEL, (b) -> this.close());
        UIElement buttons = UI.row(6, this.invite, cancel);
        buttons.relative(this.content).x(PADDING).y(1F, -(PADDING + FOOTER_H)).w(1F, -PADDING * 2).h(FOOTER_H);

        int pickerTop = PADDING + HEADER_H + 6;

        this.picker = new UICollabPlayerPicker(UIKeys.COLLAB_COOP_INVITE_EMPTY, this::updateInviteEnabled);
        this.picker.relative(this.content).xy(PADDING, pickerTop).w(1F, -PADDING * 2).h(1F, -(pickerTop + PADDING + FOOTER_H + 6));

        this.content.add(this.headerStrip, this.picker, buttons);
        this.populateOnlinePlayers();
    }

    @Override
    protected void onAdd(UIElement parent)
    {
        super.onAdd(parent);

        this.getContext().focus(this.picker.search);
    }

    @Override
    protected void renderBackground(UIContext context)
    {
        super.renderBackground(context);
        UICollabChrome.renderPane(context, this.headerStrip.area);
    }

    private void populateOnlinePlayers()
    {
        Minecraft mc = Minecraft.getInstance();
        UUID self = mc == null || mc.player == null ? null : mc.player.getUUID();
        List<Entry> entries = new ArrayList<>();

        if (mc != null && mc.getConnection() != null)
        {
            for (PlayerInfo entry : mc.getConnection().getOnlinePlayers())
            {
                UUID id = entry.getProfile() == null ? null : Players.id(entry.getProfile());
                String name = entry.getProfile() == null ? null : Players.name(entry.getProfile());

                if (id == null || name == null || name.isEmpty() || id.equals(self))
                {
                    continue;
                }

                entries.add(new Entry(id, name, true, ""));
            }
        }

        this.picker.setEntries(entries, Collections.emptyList());
    }

    private void updateInviteEnabled()
    {
        this.invite.setEnabled(this.picker.getSelectedCount() > 0);
    }

    private void send()
    {
        List<UUID> targets = this.picker.getSelectedIds();

        if (targets.isEmpty())
        {
            return;
        }

        if (CollabFilmClientNetwork.isConnected() && CollabEditSyncQueue.hasDirtyEdits())
        {
            Film film = CommitUi.liveFilm(this.filmId);

            if (film != null)
            {
                CollabCommitClientNetwork.sendCommitCreate(this.filmId, "\u0001coop", CollabFilmCache.getFilmBranch(this.filmId), film);
                CollabEditSyncQueue.markCommitted();
            }
        }

        CollabCoopClientNetwork.sendInvite(this.filmId, targets);
        this.close();
    }
}

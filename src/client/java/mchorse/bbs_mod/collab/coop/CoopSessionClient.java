package mchorse.bbs_mod.collab.coop;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.commits.CommitUi;
import mchorse.bbs_mod.collab.film.CollabEditSyncQueue;
import mchorse.bbs_mod.collab.film.CollabFilmCache;
import mchorse.bbs_mod.collab.film.CollabRecordingSync;
import mchorse.bbs_mod.collab.network.CollabCoopClientNetwork;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Client-side state and coordination for cooperative recording: pending invite popup,
 * hotkey polling, picking room lifecycle, and remote recording start/finish handling.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
@Environment(EnvType.CLIENT)
public final class CoopSessionClient
{
    public static final class Invite
    {
        public final long id;
        public final UUID host;
        public final String hostName;
        public final String filmId;
        public final String hostBranch;
        public final long durationMs;
        public final long receivedAt = System.currentTimeMillis();

        public Invite(long id, UUID host, String hostName, String filmId, String hostBranch, long durationMs)
        {
            this.id = id;
            this.host = host;
            this.hostName = hostName;
            this.filmId = filmId;
            this.hostBranch = hostBranch == null ? "" : hostBranch;
            this.durationMs = durationMs;
        }
    }

    public static final class RoomMember
    {
        public final UUID uuid;
        public final String name;
        public int pick;

        public RoomMember(UUID uuid, String name, int pick)
        {
            this.uuid = uuid;
            this.name = name;
            this.pick = pick;
        }
    }

    public static final class Room
    {
        public final long id;
        public final int phase;
        public final String filmId;
        public final UUID host;
        public final List<String> replayLabels;
        public final List<RoomMember> members;
        public final Map<UUID, float[]> mice = new HashMap<>();

        public Room(long id, int phase, String filmId, UUID host, List<String> replayLabels, List<RoomMember> members)
        {
            this.id = id;
            this.phase = phase;
            this.filmId = filmId;
            this.host = host;
            this.replayLabels = replayLabels;
            this.members = members;
        }

        public boolean isRecording()
        {
            return this.phase == CoopSession.PHASE_RECORDING;
        }
    }

    public static volatile Invite pendingInvite;
    public static volatile Room room;
    public static volatile boolean roomPendingOpen;

    private static boolean prevAccept;
    private static boolean prevDeny;

    private CoopSessionClient()
    {}

    public static boolean isInSession()
    {
        return room != null;
    }

    public static boolean isCoopTakeActive()
    {
        return room != null && room.isRecording() && CollabRecordingSync.isRecordingSessionActive();
    }

    public static void sendTakeDirect(Recorder recorder)
    {
        Room current = room;

        if (current == null || !current.isRecording())
        {
            return;
        }

        /* The server waits for the take of every member: the one that has none leaves, so the others can finish */
        if (recorder == null || recorder.hasNotStarted())
        {
            CollabRecordingSync.cancelSession();
            CollabCoopClientNetwork.sendLeave(current.id);

            return;
        }

        MapType keyframes = new MapType();

        for (KeyframeChannel<?> channel : recorder.keyframes.getChannels())
        {
            if (!channel.isEmpty())
            {
                keyframes.put(channel.getId(), channel.toData());
            }
        }

        MapType data = new MapType();

        if (!keyframes.isEmpty())
        {
            data.put("keyframes", keyframes);
        }

        if (data.isEmpty())
        {
            CollabRecordingSync.cancelSession();
            CollabCoopClientNetwork.sendLeave(current.id);

            return;
        }

        CollabRecordingSync.finishSessionData(current.filmId, recorder.exception, data);
    }

    public static void handleRequest(long id, UUID host, String hostName, String filmId, long durationMs, String hostBranch)
    {
        pendingInvite = new Invite(id, host, hostName, filmId, hostBranch, durationMs);
    }

    public static void handleRequestClosed(long id)
    {
        if (pendingInvite != null && pendingInvite.id == id)
        {
            pendingInvite = null;
        }
    }

    public static void handleRoom(long id, int phase, String filmId, UUID host, List<String> labels, List<RoomMember> members)
    {
        Room existing = room;
        Room next = new Room(id, phase, filmId, host, labels, members);

        if (existing != null && existing.id == id)
        {
            next.mice.putAll(existing.mice);
        }

        room = next;

        if (next.isRecording())
        {
            closeRoomScreen();
        }
        else if (!roomPendingOpen)
        {
            openRoomScreen();
        }
    }

    public static void handleEnd(long id, int reason)
    {
        if (pendingInvite != null && pendingInvite.id == id)
        {
            pendingInvite = null;
        }

        if (room != null && room.id == id)
        {
            room = null;
            roomPendingOpen = false;
            closeRoomScreen();
            showChat(endReasonKey(reason));
        }
    }

    private static String endReasonKey(int reason)
    {
        return switch (reason)
        {
            case CoopSession.END_MERGED -> "bbs.collab.coop.notify.merged";
            case CoopSession.END_HOST_LEFT -> "bbs.collab.coop.notify.host_left";
            case CoopSession.END_ALL_DENIED -> "bbs.collab.coop.notify.all_denied";
            case CoopSession.END_EXPIRED -> "bbs.collab.coop.notify.expired";
            case CoopSession.END_TIMEOUT -> "bbs.collab.coop.notify.timeout";
            case CoopSession.END_BRANCH_SWITCH_FAILED -> "bbs.collab.coop.notify.branch_switch_failed";
            default -> "bbs.collab.coop.notify.disbanded";
        };
    }

    public static void handleMouse(long id, UUID uuid, float nx, float ny)
    {
        Room current = room;

        if (current != null && current.id == id)
        {
            current.mice.put(uuid, new float[]{nx, ny});
        }
    }

    public static void handleBegin(long id, String filmId, int replayIndex)
    {
        Room current = room;

        if (current == null || current.id != id)
        {
            return;
        }

        Film film = resolveSessionFilm(filmId);

        if (film == null || replayIndex < 0 || replayIndex >= film.replays.getList().size()
            || !BBSModClient.getFilms().startRecording(film, replayIndex, 0, null))
        {
            CollabCoopClientNetwork.sendLeave(id);
            showChat("bbs.collab.coop.notify.begin_failed");

            return;
        }

        closeRoomScreen();
        showChat("bbs.collab.coop.notify.recording_started");
    }

    private static Film resolveSessionFilm(String filmId)
    {
        UIFilmPanel panel = CommitUi.filmPanel();
        Object panelData = panel == null ? null : panel.getData();

        if (panelData instanceof Film film && filmId.equals(film.getId()))
        {
            return film;
        }

        MapType received = CollabFilmCache.getCachedFilmData(filmId);

        if (received != null)
        {
            try
            {
                Film film = new Film();

                film.setId(filmId);
                film.fromData(received);

                return film;
            }
            catch (Exception ignored)
            {
                /* Unreadable cached copy falls back to local storage. */
            }
        }

        /* Only the host has the films of this world on its disk */
        return MinecraftClient.getInstance().isIntegratedServerRunning() ? BBSMod.getFilms().load(filmId) : null;
    }

    public static void openRoomScreen()
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        Screen current = mc.currentScreen;

        if (current != null && !(current instanceof UIScreen))
        {
            roomPendingOpen = true;

            return;
        }

        roomPendingOpen = false;

        if (UIScreen.getCurrentMenu() instanceof UICoopRoomMenu)
        {
            return;
        }

        mc.execute(() -> UIScreen.open(new UICoopRoomMenu()));
    }

    public static void closeRoomScreen()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (UIScreen.getCurrentMenu() instanceof UICoopRoomMenu menu)
        {
            mc.execute(menu::closeThisMenu);
        }
    }

    public static void update()
    {
        if (roomPendingOpen && room != null)
        {
            Screen current = MinecraftClient.getInstance().currentScreen;

            if (current == null || current instanceof UIScreen)
            {
                openRoomScreen();
            }
        }
    }

    public static void renderPopup(Batcher2D batcher, int screenW, int screenH)
    {
        Invite invite = pendingInvite;

        if (invite == null)
        {
            return;
        }

        long elapsed = System.currentTimeMillis() - invite.receivedAt;

        if (elapsed >= invite.durationMs)
        {
            pendingInvite = null;

            return;
        }

        int w = 200;
        int h = 64;
        int x = screenW - w - 6;
        int y = 6;

        batcher.dropShadow(x, y, x + w, y + h, 10, 0x66000000, 0x00000000);
        batcher.box(x, y, x + w, y + h, 0xE0181818);

        String title = UIKeys.COLLAB_COOP_POPUP_REQUEST.get().replace("{player}", invite.hostName);
        String film = UIKeys.COLLAB_COOP_POPUP_FILM.get().replace("{film}", invite.filmId);
        int fontH = batcher.getFont().getHeight();

        batcher.text(title, x + 6, y + 6, Colors.WHITE, false);
        batcher.text(film, x + 6, y + 6 + fontH + 3, Colors.GRAY, false);

        String accept = "[" + CoopKeys.COOP_ACCEPT.getKeyCombo() + "] " + UIKeys.COLLAB_COOP_POPUP_ACCEPT.get();
        String deny = "[" + CoopKeys.COOP_DENY.getKeyCombo() + "] " + UIKeys.COLLAB_COOP_POPUP_DENY.get();

        batcher.text(accept, x + 6, y + 6 + (fontH + 3) * 2, 0xFF7CFC7C, false);
        batcher.text(deny, x + 6 + batcher.getFont().getWidth(accept) + 10, y + 6 + (fontH + 3) * 2, 0xFFFF7C7C, false);

        int barY = y + h - 4;
        float progress = 1F - (float) elapsed / (float) invite.durationMs;

        batcher.box(x, barY, x + w, y + h, 0xFF2A2A2A);

        if (progress > 0F)
        {
            batcher.box(x, barY, x + (int) (w * progress), y + h, 0xFF4C8BF5 | Colors.A100);
        }
    }

    public static void pollPopupKeys()
    {
        Invite invite = pendingInvite;

        if (invite == null)
        {
            prevAccept = false;
            prevDeny = false;

            return;
        }

        Screen current = MinecraftClient.getInstance().currentScreen;
        boolean allow;

        if (current == null)
        {
            allow = true;
        }
        else if (current instanceof UIScreen)
        {
            UIBaseMenu menu = UIScreen.getCurrentMenu();

            allow = menu != null && menu.context != null && !menu.context.isFocused();
        }
        else
        {
            allow = false;
        }

        if (!allow)
        {
            prevAccept = false;
            prevDeny = false;

            return;
        }

        boolean accept = CoopKeys.COOP_ACCEPT.isHeld();
        boolean deny = CoopKeys.COOP_DENY.isHeld();

        if (accept && !prevAccept)
        {
            Film filmToCommit = prepareInviteAccept(invite);

            pendingInvite = null;
            CollabCoopClientNetwork.sendRespond(invite.id, true, filmToCommit, CollabFilmCache.getFilmBranch(invite.filmId));
        }
        else if (deny && !prevDeny)
        {
            pendingInvite = null;
            CollabCoopClientNetwork.sendRespond(invite.id, false);
        }

        prevAccept = accept;
        prevDeny = deny;
    }

    private static Film prepareInviteAccept(Invite invite)
    {
        UIFilmPanel panel = CommitUi.filmPanel();

        Film film = panel == null ? null : panel.getData();

        if (film == null)
        {
            return null;
        }

        if (invite.filmId == null || !invite.filmId.equals(film.getId()))
        {
            return null;
        }

        CollabEditSyncQueue.flushNow(panel);

        String localBranch = CollabFilmCache.getFilmBranch(invite.filmId);

        if (!invite.hostBranch.isEmpty() && !invite.hostBranch.equals(localBranch))
        {
            CollabEditSyncQueue.clear();

            return film;
        }

        return null;
    }

    public static void reset()
    {
        pendingInvite = null;
        room = null;
        roomPendingOpen = false;
        prevAccept = false;
        prevDeny = false;
    }

    private static void showChat(String langKey)
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        if (mc.player != null)
        {
            mc.player.sendMessage(Text.translatable(langKey), false);
        }
    }
}

package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.collab.presence.CollabPresenceClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.UIScreen;

import net.minecraft.client.MinecraftClient;

import java.util.UUID;

/**
 * Client coordinator for active-editor film snapshots across join, leave, small hide/reappear,
 * and replay structure mutations.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmSnapshotClient
{
    private static final long LEAVE_DEDUP_MS = 500L;
    private static final long CLOSE_SUPPRESS_MS = 5000L;
    private static final long REENTER_SKIP_MS = 1500L;

    private static volatile String lastLeaveFilmId = "";
    private static volatile long lastLeaveAt;
    private static volatile String closeSuppressFilmId = "";
    private static volatile long closeSuppressUntil;
    private static volatile String reenterSkipFilmId = "";
    private static volatile long reenterSkipUntil;

    public static void handleJoinSourceRequest(UUID requesterId, String filmId)
    {
        UIFilmPanel panel = getOpenFilmPanel();

        if (requesterId == null || filmId == null || filmId.isEmpty() || panel == null || panel.getData() == null)
        {
            return;
        }

        Film film = panel.getData();

        if (!filmId.equals(film.getId()) || MinecraftClient.getInstance().player == null)
        {
            return;
        }

        CollabFilmClientNetwork.sendFilmJoinSnapshot(requesterId, filmId, film);
    }

    public static void sendLeaveSnapshotIfRecent(String filmId, Film film)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || filmId.isEmpty() || film == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (filmId.equals(lastLeaveFilmId) && now - lastLeaveAt < LEAVE_DEDUP_MS)
        {
            return;
        }

        lastLeaveFilmId = filmId;
        lastLeaveAt = now;
        CollabFilmClientNetwork.sendFilmLeaveSnapshot(filmId, film);
    }

    public static void onFilmDisappear(UIFilmPanel panel)
    {
        if (panel == null || panel.getData() == null)
        {
            return;
        }

        Film film = panel.getData();
        String filmId = film.getId();

        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        if (panel.hasUnsavedChanges())
        {
            sendLeaveSnapshotIfRecent(filmId, film);
        }

        markCloseSaveBroadcastSuppressed(filmId);
        CollabFilmClientNetwork.sendFilmJoinRequest("");
        CollabFilmClientNetwork.sendReplaySelection(filmId, -1);
        CollabPresenceClient.sendLeaveCursor(filmId, panel.getCursor());
        CollabFilmClientNetwork.sendFilmSelection("");
        CollabFilmClientNetwork.sendFilmScreen("");
    }

    public static void onFilmAppear(UIFilmPanel panel)
    {
        if (panel == null || !panel.isVisible() || panel.getData() == null || !CollabFilmClientNetwork.isConnected())
        {
            return;
        }

        Film film = panel.getData();
        String filmId = film.getId();

        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        CollabFilmClientNetwork.sendFilmScreen(filmId);

        if (consumeReenterSkip(filmId))
        {
            return;
        }

        CollabPresenceClient.clearCursors();
        CollabFilmClientNetwork.sendFilmSelection(filmId);

        int replayIdx = CollabPresenceClient.getCurrentReplayIndex(panel, film);

        CollabFilmClientNetwork.sendReplaySelection(filmId, replayIdx);
        CollabFilmClientNetwork.sendFilmJoinRequest(filmId);
        reannounceReplaySelection(panel, filmId);
    }

    public static void onFilmFilled(UIFilmPanel panel, Film film)
    {
        if (panel == null || film == null || film.getId() == null || film.getId().isEmpty())
        {
            return;
        }

        String filmId = film.getId();

        if (CollabFilmCache.isCachedFilmLoad(filmId))
        {
            markReenterSkip(filmId);
        }

        CollabFilmClientNetwork.sendFilmSelection(filmId);
        CollabFilmClientNetwork.sendFilmScreen(filmId);
        CollabFilmClientNetwork.sendReplaySelection(filmId, CollabPresenceClient.getCurrentReplayIndex(panel, film));
        CollabFilmClientNetwork.sendFilmJoinRequest(filmId);
        reannounceReplaySelection(panel, filmId);
    }

    public static void onFilmClosed(UIFilmPanel panel, Film film)
    {
        if (panel == null)
        {
            return;
        }

        if (film != null && film.getId() != null && !film.getId().isEmpty())
        {
            boolean remote = MinecraftClient.getInstance().getServer() == null;

            if (remote && panel.hasUnsavedChanges())
            {
                sendLeaveSnapshotIfRecent(film.getId(), film);
            }

            markCloseSaveBroadcastSuppressed(film.getId());
            CollabFilmClientNetwork.sendFilmJoinRequest("");
            CollabPresenceClient.sendLeaveCursor(film.getId(), panel.getCursor());
            CollabFilmClientNetwork.sendReplaySelection(film.getId(), -1);
            CollabFilmClientNetwork.sendReplayFormLock(film.getId(), -1);
        }

        CollabFilmClientNetwork.sendFilmSelection("");
        CollabFilmClientNetwork.sendFilmScreen("");
        CollabPresenceClient.clearCursors();
    }

    public static void onFilmTabClosed(UIFilmPanel panel, Film film)
    {
        if (panel == null || film == null || film.getId() == null || film.getId().isEmpty())
        {
            return;
        }

        CollabFilmClientNetwork.sendFilmJoinRequest("");
        CollabPresenceClient.sendLeaveCursor(film.getId(), panel.getCursor());
        CollabFilmClientNetwork.sendReplaySelection(film.getId(), -1);
        CollabFilmClientNetwork.sendReplayFormLock(film.getId(), -1);
        CollabFilmClientNetwork.sendFilmSelection("");
        CollabFilmClientNetwork.sendFilmScreen("");
        CollabPresenceClient.clearCursors();
    }

    public static void markCloseSaveBroadcastSuppressed(String filmId)
    {
        closeSuppressFilmId = filmId == null ? "" : filmId;
        closeSuppressUntil = System.currentTimeMillis() + CLOSE_SUPPRESS_MS;
    }

    public static boolean consumeCloseSaveBroadcastSuppressed(String filmId)
    {
        long now = System.currentTimeMillis();
        boolean match = filmId != null && filmId.equals(closeSuppressFilmId) && now <= closeSuppressUntil;

        if (match || now > closeSuppressUntil)
        {
            closeSuppressFilmId = "";
            closeSuppressUntil = 0L;
        }

        return match;
    }

    public static void markReenterSkip(String filmId)
    {
        reenterSkipFilmId = filmId == null ? "" : filmId;
        reenterSkipUntil = System.currentTimeMillis() + REENTER_SKIP_MS;
    }

    private static boolean consumeReenterSkip(String filmId)
    {
        long now = System.currentTimeMillis();
        boolean match = filmId != null && filmId.equals(reenterSkipFilmId) && now <= reenterSkipUntil;

        if (match || now > reenterSkipUntil)
        {
            reenterSkipFilmId = "";
            reenterSkipUntil = 0L;
        }

        return match;
    }

    public static void reannounceReplaySelection(UIFilmPanel panel, String filmId)
    {
        scheduleReannounce(panel, filmId, 150L);
        scheduleReannounce(panel, filmId, 450L);
        scheduleReannounce(panel, filmId, 900L);
    }

    private static void scheduleReannounce(UIFilmPanel panel, String filmId, long delayMs)
    {
        Thread thread = new Thread(() ->
        {
            try
            {
                Thread.sleep(delayMs);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();

                return;
            }

            MinecraftClient.getInstance().execute(() ->
            {
                if (!CollabFilmClientNetwork.isConnected() || panel == null || !panel.isVisible() || panel.getData() == null)
                {
                    return;
                }

                Film current = panel.getData();

                if (filmId.equals(current.getId()))
                {
                    CollabFilmClientNetwork.sendReplaySelection(filmId, CollabPresenceClient.getCurrentReplayIndex(panel, current));
                }
            });
        }, "BBS-Collab-ReplaySelectReannounce");

        thread.setDaemon(true);
        thread.start();
    }

    public static UIFilmPanel getOpenFilmPanel()
    {
        UIBaseMenu menu = UIScreen.getCurrentMenu();
        UIDashboard dashboard = menu instanceof UIDashboard open ? open : BBSModClient.getDashboardIfCreated();

        return dashboard == null ? null : dashboard.getPanel(UIFilmPanel.class);
    }

    public static void reset()
    {
        lastLeaveFilmId = "";
        lastLeaveAt = 0L;
        closeSuppressFilmId = "";
        closeSuppressUntil = 0L;
        reenterSkipFilmId = "";
        reenterSkipUntil = 0L;
    }

    private CollabFilmSnapshotClient()
    {}
}

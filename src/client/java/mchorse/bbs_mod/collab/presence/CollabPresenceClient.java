package mchorse.bbs_mod.collab.presence;

import mchorse.bbs_mod.collab.network.CollabFilmClientNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.ui.film.UIFilmPanel;

import net.minecraft.client.MinecraftClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side live presence state for film editing: collaborator colors, smoothed remote
 * cursors/playheads, open-film selections, per-replay selections, replay form locks, and
 * pending throttled cursor/selection dispatches.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabPresenceClient
{
    private static final long CURSOR_SEND_INTERVAL_MS = 50L;

    private static final Map<UUID, Integer> PLAYER_COLORS = new ConcurrentHashMap<>();
    private static final Map<UUID, CollabPresenceTypes.CursorPosition> PLAYER_CURSORS = new ConcurrentHashMap<>();
    private static final Map<UUID, String> FILM_SELECTIONS = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> REPLAY_SELECTIONS = new ConcurrentHashMap<>();
    private static final Map<String, Map<Integer, UUID>> REPLAY_FORM_LOCKS = new ConcurrentHashMap<>();

    private static volatile String lastLocalFilmId = "";
    private static volatile int lastLocalReplayIndex = -1;
    private static volatile long lastCursorSentMs;
    private static volatile PendingCursor pendingCursor;

    private record PendingCursor(String filmId, int editorType, float tick, float row, List<Integer> selectedIndices, int playheadTick)
    {}

    public static int getPlayerColor(UUID playerId)
    {
        if (playerId == null)
        {
            return 0xFFFFFF;
        }

        return PLAYER_COLORS.getOrDefault(playerId, 0x55AAFF);
    }

    public static void setPlayerColor(UUID playerId, int color)
    {
        if (playerId != null)
        {
            PLAYER_COLORS.put(playerId, color);
        }
    }

    public static Map<UUID, CollabPresenceTypes.CursorPosition> getCursors()
    {
        return PLAYER_CURSORS;
    }

    public static Map<UUID, String> getFilmSelections()
    {
        return Collections.unmodifiableMap(new HashMap<>(FILM_SELECTIONS));
    }

    public static void applyCursorPacket(boolean full, Map<UUID, CollabPresenceTypes.CursorPosition> incoming)
    {
        for (Map.Entry<UUID, CollabPresenceTypes.CursorPosition> entry : incoming.entrySet())
        {
            CollabPresenceTypes.CursorPosition cursor = entry.getValue();

            if (cursor.editorType < 0)
            {
                PLAYER_CURSORS.remove(entry.getKey());

                continue;
            }

            CollabPresenceTypes.CursorPosition existing = PLAYER_CURSORS.get(entry.getKey());

            if (existing != null)
            {
                existing.updateTarget(cursor.editorType, cursor.targetTick, cursor.targetRow, cursor.selectedIndices, cursor.playheadTick);
            }
            else
            {
                PLAYER_CURSORS.put(entry.getKey(), cursor);
            }
        }

        if (full)
        {
            PLAYER_CURSORS.keySet().retainAll(incoming.keySet());
        }
    }

    public static void clearCursors()
    {
        PLAYER_CURSORS.clear();
    }

    public static void stepCursors()
    {
        if (PLAYER_CURSORS.isEmpty())
        {
            return;
        }

        long now = System.currentTimeMillis();

        for (CollabPresenceTypes.CursorPosition cursor : PLAYER_CURSORS.values())
        {
            cursor.stepInterpolation(now);
        }
    }

    public static void replaceFilmSelections(Map<UUID, String> selections)
    {
        FILM_SELECTIONS.clear();

        if (selections != null)
        {
            FILM_SELECTIONS.putAll(selections);
        }
    }

    public static void replaceReplaySelections(Map<UUID, Integer> selections)
    {
        REPLAY_SELECTIONS.clear();

        if (selections != null)
        {
            REPLAY_SELECTIONS.putAll(selections);
        }
    }

    public static void replaceReplayFormLocks(Map<UUID, String> rawLocks)
    {
        REPLAY_FORM_LOCKS.clear();

        if (rawLocks == null)
        {
            return;
        }

        for (Map.Entry<UUID, String> entry : rawLocks.entrySet())
        {
            String value = entry.getValue();
            int sep = value == null ? -1 : value.lastIndexOf('|');

            if (sep <= 0 || sep >= value.length() - 1)
            {
                continue;
            }

            String filmId = value.substring(0, sep);

            try
            {
                int replayIndex = Integer.parseInt(value.substring(sep + 1));

                REPLAY_FORM_LOCKS.computeIfAbsent(filmId, (k) -> new ConcurrentHashMap<>())
                    .putIfAbsent(replayIndex, entry.getKey());
            }
            catch (NumberFormatException ignored)
            {}
        }
    }

    public static boolean isReplayFormLocked(String filmId, int replayIndex)
    {
        if (!CollabFilmClientNetwork.isConnected() || filmId == null || replayIndex < 0)
        {
            return false;
        }

        Map<Integer, UUID> locks = REPLAY_FORM_LOCKS.get(filmId);

        if (locks == null)
        {
            return false;
        }

        UUID owner = locks.get(replayIndex);

        if (owner == null)
        {
            return false;
        }

        UUID localId = localPlayerUuid();

        return localId != null && !owner.equals(localId);
    }

    public static UUID getReplayFormLockOwner(String filmId, int replayIndex)
    {
        Map<Integer, UUID> locks = filmId == null ? null : REPLAY_FORM_LOCKS.get(filmId);

        return locks == null ? null : locks.get(replayIndex);
    }

    public static boolean hasOtherEditor(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return false;
        }

        UUID localId = localPlayerUuid();

        for (Map.Entry<UUID, String> entry : FILM_SELECTIONS.entrySet())
        {
            if (filmId.equals(entry.getValue()) && !entry.getKey().equals(localId))
            {
                return true;
            }
        }

        return false;
    }

    public static List<UUID> getPlayersInFilm(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return Collections.emptyList();
        }

        UUID localId = localPlayerUuid();
        List<UUID> out = new ArrayList<>();

        for (Map.Entry<UUID, String> entry : FILM_SELECTIONS.entrySet())
        {
            if (filmId.equals(entry.getValue()) && !entry.getKey().equals(localId))
            {
                out.add(entry.getKey());
            }
        }

        return out;
    }

    public static List<UUID> getPlayersOnReplay(String filmId, int replayIndex)
    {
        if (filmId == null || filmId.isEmpty() || replayIndex < 0)
        {
            return Collections.emptyList();
        }

        UUID localId = localPlayerUuid();
        List<UUID> out = new ArrayList<>();

        for (Map.Entry<UUID, Integer> entry : REPLAY_SELECTIONS.entrySet())
        {
            UUID playerId = entry.getKey();

            if (entry.getValue() == replayIndex
                && !playerId.equals(localId)
                && filmId.equals(FILM_SELECTIONS.get(playerId)))
            {
                out.add(playerId);
            }
        }

        return out;
    }

    public static void setLocalFilmSelection(String filmId)
    {
        if (filmId != null && !filmId.isEmpty())
        {
            lastLocalFilmId = filmId;
        }

        UUID localId = localPlayerUuid();

        if (localId == null)
        {
            return;
        }

        if (filmId == null || filmId.isEmpty())
        {
            FILM_SELECTIONS.remove(localId);
            REPLAY_SELECTIONS.remove(localId);
        }
        else
        {
            FILM_SELECTIONS.put(localId, filmId);
        }
    }

    public static void setLocalReplaySelection(String filmId, int replayIndex)
    {
        if (replayIndex >= 0)
        {
            lastLocalReplayIndex = replayIndex;
        }

        UUID localId = localPlayerUuid();

        if (localId == null)
        {
            return;
        }

        if (filmId == null || filmId.isEmpty() || replayIndex < 0)
        {
            REPLAY_SELECTIONS.remove(localId);
        }
        else
        {
            FILM_SELECTIONS.put(localId, filmId);
            REPLAY_SELECTIONS.put(localId, replayIndex);
        }
    }

    public static String getLastLocalFilmId()
    {
        return lastLocalFilmId;
    }

    public static int getLastLocalReplayIndex()
    {
        return lastLocalReplayIndex;
    }

    public static void sendCursorThrottled(String filmId, int editorType, float tick, float row, List<Integer> selectedIndices, int playheadTick)
    {
        if (!CollabFilmClientNetwork.isConnected() || MinecraftClient.getInstance().player == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (editorType >= 0 && now - lastCursorSentMs < CURSOR_SEND_INTERVAL_MS)
        {
            pendingCursor = new PendingCursor(filmId, editorType, tick, row, selectedIndices, playheadTick);

            return;
        }

        lastCursorSentMs = now;
        pendingCursor = null;
        CollabFilmClientNetwork.sendCursorPosition(filmId, editorType, tick, row, selectedIndices, playheadTick);
    }

    public static void flushPendingCursor()
    {
        PendingCursor pending = pendingCursor;

        if (pending == null)
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastCursorSentMs < CURSOR_SEND_INTERVAL_MS)
        {
            return;
        }

        pendingCursor = null;
        lastCursorSentMs = now;
        CollabFilmClientNetwork.sendCursorPosition(
            pending.filmId(),
            pending.editorType(),
            pending.tick(),
            pending.row(),
            pending.selectedIndices(),
            pending.playheadTick()
        );
    }

    public static void sendLeaveCursor(String filmId, int playheadTick)
    {
        pendingCursor = null;

        if (CollabFilmClientNetwork.isConnected() && filmId != null && !filmId.isEmpty())
        {
            CollabFilmClientNetwork.sendCursorPosition(filmId, -1, -1F, -1F, Collections.emptyList(), playheadTick);
        }
    }

    public static int getCurrentReplayIndex(UIFilmPanel panel, Film film)
    {
        if (panel == null || panel.replayEditor == null || film == null)
        {
            return -1;
        }

        Replay replay = panel.replayEditor.getReplay();
        int idx = film.replays.getList().indexOf(replay);

        if (idx >= 0)
        {
            return idx;
        }

        if (panel.replayEditor.replaysList != null && panel.replayEditor.replaysList.replays != null)
        {
            Replay selected = panel.replayEditor.replaysList.replays.getSelectedReplayFirst();

            return selected == null ? -1 : film.replays.getList().indexOf(selected);
        }

        return -1;
    }

    public static Map<UUID, Integer> snapshotPlayerColors()
    {
        return new HashMap<>(PLAYER_COLORS);
    }

    public static void clearFilmBranchState(String filmId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        REPLAY_FORM_LOCKS.remove(filmId);
        REPLAY_SELECTIONS.keySet().removeIf((uuid) -> filmId.equals(FILM_SELECTIONS.get(uuid)));
    }

    public static void reset()
    {
        PLAYER_COLORS.clear();
        PLAYER_CURSORS.clear();
        FILM_SELECTIONS.clear();
        REPLAY_SELECTIONS.clear();
        REPLAY_FORM_LOCKS.clear();
        lastLocalFilmId = "";
        lastLocalReplayIndex = -1;
        lastCursorSentMs = 0L;
        pendingCursor = null;
    }

    private static UUID localPlayerUuid()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.player == null ? null : mc.player.getUuid();
    }

    private CollabPresenceClient()
    {}
}

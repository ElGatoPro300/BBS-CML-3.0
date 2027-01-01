package mchorse.bbs_mod.collab.presence;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmLiveEdits;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.film.ReplayStructureHelper;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.platform.Ids;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import io.netty.buffer.Unpooled;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;

/**
 * Authoritative server state for live film editor presence: player colors, active film/replay
 * selections, remote cursors/playheads, replay form locks, replay swaps, and damage control.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabPresenceServer
{
    private static final AtomicInteger COLOR_COUNTER = new AtomicInteger();

    private static final ConcurrentHashMap<UUID, Integer> PLAYER_COLORS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, CollabPresenceTypes.ServerCursorState> PLAYER_CURSORS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String> PLAYER_EDITING_FILM = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, Integer> PLAYER_REPLAY_SELECTIONS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String> PLAYER_REPLAY_FORM_LOCKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, LinkedHashSet<UUID>> FILM_ENTRY_ORDER = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, String> PLAYER_FILM_SCREEN = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Boolean> TRACKED_DAMAGE_WORLDS = new ConcurrentHashMap<>();

    public static void onPlayerJoin(MinecraftServer server, ServerPlayer joining)
    {
        if (server == null || joining == null)
        {
            return;
        }

        UUID joinId = joining.getUUID();
        Set<Integer> used = new HashSet<>(PLAYER_COLORS.values());
        int color = CollabPresenceTypes.pickAvailableColor(used, COLOR_COUNTER.getAndIncrement());

        PLAYER_COLORS.put(joinId, color);
        broadcastColor(server, joinId, color);

        for (Map.Entry<UUID, Integer> entry : PLAYER_COLORS.entrySet())
        {
            if (!entry.getKey().equals(joinId))
            {
                sendColorTo(joining, entry.getKey(), entry.getValue());
            }
        }

        sendAllFilmSelectionsTo(joining);
        sendAllReplaySelectionsTo(joining);
        sendAllReplayFormLocksTo(joining);
    }

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayer player)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID playerId = player.getUUID();
        String prevFilm = PLAYER_EDITING_FILM.remove(playerId);
        CollabPresenceTypes.ServerCursorState removedCursor = PLAYER_CURSORS.remove(playerId);

        PLAYER_REPLAY_SELECTIONS.remove(playerId);
        String prevLock = PLAYER_REPLAY_FORM_LOCKS.remove(playerId);
        String prevScreenFilm = PLAYER_FILM_SCREEN.remove(playerId);

        removeFromAllEntryOrders(playerId);

        String affectedFilm = prevFilm != null ? prevFilm : (removedCursor == null ? null : removedCursor.filmId);

        if (affectedFilm != null && !affectedFilm.isEmpty())
        {
            broadcastCursorSnapshot(server, affectedFilm);
        }

        if (prevFilm != null)
        {
            broadcastFilmSelections(server);
        }

        broadcastReplaySelections(server, prevFilm == null ? "" : prevFilm);

        if (prevLock != null)
        {
            broadcastReplayFormLocks(server);
        }

        if (prevScreenFilm != null && PLAYER_FILM_SCREEN.isEmpty())
        {
            resetDamageAcrossWorlds(server);
        }

        CollabCommitNetwork.onPlayerDisconnect(server, player, prevFilm, prevScreenFilm);
    }

    public static void reset()
    {
        PLAYER_COLORS.clear();
        PLAYER_CURSORS.clear();
        PLAYER_EDITING_FILM.clear();
        PLAYER_REPLAY_SELECTIONS.clear();
        PLAYER_REPLAY_FORM_LOCKS.clear();
        FILM_ENTRY_ORDER.clear();
        PLAYER_FILM_SCREEN.clear();
        TRACKED_DAMAGE_WORLDS.clear();
    }

    /** @param eligible whose copy of the film can be trusted: the one of somebody who cannot edit it is not */
    public static UUID findFilmSnapshotSource(String filmId, UUID requesterId, String branch, Predicate<UUID> eligible)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return null;
        }

        String key = entryKey(filmId, branch);
        LinkedHashSet<UUID> order = FILM_ENTRY_ORDER.get(key);

        if (order != null)
        {
            for (UUID candidate : order)
            {
                if (!candidate.equals(requesterId) && filmId.equals(PLAYER_EDITING_FILM.get(candidate)) && eligible.test(candidate))
                {
                    return candidate;
                }
            }
        }

        for (Map.Entry<UUID, String> entry : PLAYER_EDITING_FILM.entrySet())
        {
            UUID candidate = entry.getKey();

            if (!candidate.equals(requesterId)
                && filmId.equals(entry.getValue())
                && CollabFilmBranchBridge.branchOf(filmId, candidate).equals(branch)
                && eligible.test(candidate))
            {
                return candidate;
            }
        }

        return null;
    }

    public static boolean hasOtherEditor(UUID excludedPlayerId, String filmId, String branch)
    {
        for (Map.Entry<UUID, String> entry : PLAYER_EDITING_FILM.entrySet())
        {
            UUID id = entry.getKey();

            if (!id.equals(excludedPlayerId)
                && filmId.equals(entry.getValue())
                && CollabFilmBranchBridge.branchOf(filmId, id).equals(branch))
            {
                return true;
            }
        }

        return false;
    }

    public static void recordEditorEntry(String filmId, UUID playerId, String branch)
    {
        if (filmId == null || filmId.isEmpty() || playerId == null)
        {
            return;
        }

        removeFromAllEntryOrders(playerId);
        PLAYER_EDITING_FILM.put(playerId, filmId);
        FILM_ENTRY_ORDER.computeIfAbsent(entryKey(filmId, branch), (k) -> new LinkedHashSet<>()).add(playerId);
    }

    public static String getEditingFilm(UUID playerId)
    {
        return PLAYER_EDITING_FILM.get(playerId);
    }

    public static void handleCursorPosition(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();
        int editorType = buf.readInt();
        float tick = buf.readFloat();
        float row = buf.readFloat();
        int selCount = Math.max(0, Math.min(buf.readInt(), 4096));
        List<Integer> selected = new ArrayList<>(selCount);

        for (int i = 0; i < selCount; i++)
        {
            selected.add(buf.readInt());
        }

        int playheadTick = buf.isReadable() ? buf.readInt() : -1;

        server.execute(() ->
        {
            UUID playerId = player.getUUID();
            CollabPresenceTypes.ServerCursorState state = PLAYER_CURSORS.computeIfAbsent(playerId, (k) -> new CollabPresenceTypes.ServerCursorState());

            state.filmId = filmId;
            state.editorType = editorType;
            state.tick = tick;
            state.row = row;
            state.selectedIndices = selected;
            state.playheadTick = playheadTick;

            if (filmId != null && !filmId.isEmpty())
            {
                broadcastCursorSnapshot(server, filmId);
            }
        });
    }

    public static void handleFilmSelection(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();

        server.execute(() ->
        {
            UUID playerId = player.getUUID();
            String prev = PLAYER_EDITING_FILM.get(playerId);

            if (filmId == null || filmId.isEmpty())
            {
                PLAYER_EDITING_FILM.remove(playerId);
                PLAYER_CURSORS.remove(playerId);
                PLAYER_REPLAY_SELECTIONS.remove(playerId);
                removeFromAllEntryOrders(playerId);
                broadcastReplaySelections(server, prev == null ? "" : prev);
            }
            else
            {
                if (!filmId.equals(prev))
                {
                    PLAYER_REPLAY_SELECTIONS.remove(playerId);
                }

                String branch = CollabFilmBranchBridge.branchOf(filmId, playerId);

                recordEditorEntry(filmId, playerId, branch);
                CollabCommitNetwork.syncFilmBranchState(server, player, filmId);
                CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
            }

            if (prev != null && !prev.equals(filmId))
            {
                broadcastCursorSnapshot(server, prev);
                CollabCommitNetwork.broadcastPlayerCommitPositions(server, prev);
            }

            broadcastFilmSelections(server);
        });
    }

    public static void handleReplaySelection(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();
        int replayIndex = buf.readInt();

        server.execute(() ->
        {
            UUID playerId = player.getUUID();

            if (replayIndex < 0)
            {
                PLAYER_REPLAY_SELECTIONS.remove(playerId);
            }
            else
            {
                PLAYER_REPLAY_SELECTIONS.put(playerId, replayIndex);
            }

            broadcastReplaySelections(server, filmId);
        });
    }

    public static void handleReplayFormLock(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();
        int replayIndex = buf.readInt();

        server.execute(() ->
        {
            UUID playerId = player.getUUID();

            if (replayIndex < 0 || filmId == null || filmId.isEmpty())
            {
                PLAYER_REPLAY_FORM_LOCKS.remove(playerId);
            }
            else
            {
                PLAYER_REPLAY_FORM_LOCKS.put(playerId, filmId + "|" + replayIndex);
            }

            broadcastReplayFormLocks(server);
        });
    }

    public static void handleReplaySwap(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();
        int from = buf.readInt();
        int to = buf.readInt();

        server.execute(() ->
        {
            String branch = CollabFilmBranchBridge.branchOf(filmId, player.getUUID());

            if (!CollabFilmWriteGuard.canWrite(player, filmId, branch))
            {
                return;
            }

            CollabFilmLiveEdits.moveReplay(filmId, branch, player.getUUID(), from, to);

            for (ServerPlayer other : server.getPlayerList().getPlayers())
            {
                if (other.getUUID().equals(player.getUUID()))
                {
                    continue;
                }

                if (!sameBranch(filmId, player.getUUID(), other.getUUID(), branch))
                {
                    continue;
                }

                FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

                out.writeUtf(filmId);
                out.writeInt(from);
                out.writeInt(to);
                CollabFilmNetwork.send(other, CollabFilmNetwork.CLIENT_REPLAY_SWAP, out);
            }
        });
    }

    public static void handleFilmScreen(MinecraftServer server, ServerPlayer player, FriendlyByteBuf buf)
    {
        String filmId = buf.readUtf();

        server.execute(() ->
        {
            UUID playerId = player.getUUID();
            String prev = PLAYER_FILM_SCREEN.get(playerId);
            boolean wasEmpty = PLAYER_FILM_SCREEN.isEmpty();

            if (filmId == null || filmId.isEmpty())
            {
                PLAYER_FILM_SCREEN.remove(playerId);

                if (PLAYER_FILM_SCREEN.isEmpty())
                {
                    resetDamageAcrossWorlds(server);
                }

                if (prev != null && !prev.isEmpty())
                {
                    CollabCommitNetwork.broadcastPlayerCommitPositions(server, prev);
                }
            }
            else
            {
                PLAYER_FILM_SCREEN.put(playerId, filmId);

                if (wasEmpty)
                {
                    for (ServerLevel world : server.getAllLevels())
                    {
                        String worldKey = Ids.of(world.dimension()).toString();

                        if (TRACKED_DAMAGE_WORLDS.putIfAbsent(worldKey, Boolean.TRUE) == null)
                        {
                            BBSMod.getActions().trackSession(world);
                        }
                    }
                }

                if (prev != null && !prev.isEmpty() && !prev.equals(filmId))
                {
                    CollabCommitNetwork.broadcastPlayerCommitPositions(server, prev);
                }

                CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
            }
        });
    }

    public static void remapReplaySelections(MinecraftServer server, String filmId, String branch, Film oldFilm, Film newFilm)
    {
        if (oldFilm == null || newFilm == null)
        {
            return;
        }

        Map<UUID, Integer> branchSelections = new HashMap<>();

        for (Map.Entry<UUID, Integer> entry : PLAYER_REPLAY_SELECTIONS.entrySet())
        {
            UUID pid = entry.getKey();

            if (filmId.equals(PLAYER_EDITING_FILM.get(pid)) && branch.equals(CollabFilmBranchBridge.branchOf(filmId, pid)))
            {
                branchSelections.put(pid, entry.getValue());
            }
        }

        if (branchSelections.isEmpty())
        {
            return;
        }

        ReplayStructureHelper.remapReplaySelections(oldFilm, newFilm, branchSelections);

        for (Map.Entry<UUID, Integer> entry : branchSelections.entrySet())
        {
            PLAYER_REPLAY_SELECTIONS.put(entry.getKey(), entry.getValue());
        }

        if (server != null)
        {
            broadcastReplaySelections(server, filmId);
        }
    }

    public static void broadcastFilmSelections(MinecraftServer server)
    {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sendAllFilmSelectionsTo(player);
        }
    }

    public static void broadcastReplaySelections(MinecraftServer server, String filmId)
    {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sendAllReplaySelectionsTo(player);
        }
    }

    public static void broadcastCursorSnapshot(MinecraftServer server, String filmId)
    {
        for (ServerPlayer recipient : server.getPlayerList().getPlayers())
        {
            UUID recipientId = recipient.getUUID();
            String recipientFilm = PLAYER_EDITING_FILM.get(recipientId);

            if (recipientFilm == null)
            {
                CollabPresenceTypes.ServerCursorState own = PLAYER_CURSORS.get(recipientId);

                recipientFilm = own == null ? null : own.filmId;
            }

            if (!filmId.equals(recipientFilm))
            {
                continue;
            }

            String recipientBranch = CollabFilmBranchBridge.branchOf(filmId, recipientId);
            List<Map.Entry<UUID, CollabPresenceTypes.ServerCursorState>> visible = new ArrayList<>();

            for (Map.Entry<UUID, CollabPresenceTypes.ServerCursorState> entry : PLAYER_CURSORS.entrySet())
            {
                UUID senderId = entry.getKey();

                if (senderId.equals(recipientId) || !filmId.equals(entry.getValue().filmId))
                {
                    continue;
                }

                if (recipientBranch.equals(CollabFilmBranchBridge.branchOf(filmId, senderId)))
                {
                    visible.add(entry);
                }
            }

            FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

            out.writeBoolean(true);
            out.writeInt(visible.size());

            for (Map.Entry<UUID, CollabPresenceTypes.ServerCursorState> entry : visible)
            {
                CollabPresenceTypes.ServerCursorState cursor = entry.getValue();
                List<Integer> selected = cursor.selectedIndices == null ? List.of() : cursor.selectedIndices;

                out.writeUUID(entry.getKey());
                out.writeInt(cursor.editorType);
                out.writeFloat(cursor.tick);
                out.writeFloat(cursor.row);
                out.writeInt(selected.size());

                for (Integer idx : selected)
                {
                    out.writeInt(idx);
                }

                out.writeInt(cursor.playheadTick);
            }

            CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_CURSOR_POSITION, out);
        }
    }

    private static void resetDamageAcrossWorlds(MinecraftServer server)
    {
        if (server == null)
        {
            return;
        }

        for (ServerLevel world : server.getAllLevels())
        {
            BBSMod.getActions().resetSession(world);
        }

        TRACKED_DAMAGE_WORLDS.clear();
    }

    private static void broadcastColor(MinecraftServer server, UUID playerId, int color)
    {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sendColorTo(player, playerId, color);
        }
    }

    private static void sendColorTo(ServerPlayer recipient, UUID playerId, int color)
    {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

        out.writeUUID(playerId);
        out.writeInt(color);
        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_PLAYER_COLOR, out);
    }

    private static void sendAllFilmSelectionsTo(ServerPlayer recipient)
    {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

        out.writeInt(PLAYER_EDITING_FILM.size());

        for (Map.Entry<UUID, String> entry : PLAYER_EDITING_FILM.entrySet())
        {
            out.writeUUID(entry.getKey());
            out.writeUtf(entry.getValue());
        }

        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_FILM_SELECTIONS, out);
    }

    private static void sendAllReplaySelectionsTo(ServerPlayer recipient)
    {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

        out.writeInt(PLAYER_REPLAY_SELECTIONS.size());

        for (Map.Entry<UUID, Integer> entry : PLAYER_REPLAY_SELECTIONS.entrySet())
        {
            out.writeUUID(entry.getKey());
            out.writeInt(entry.getValue());
        }

        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_REPLAY_SELECTIONS, out);
    }

    public static boolean isTrackingFilm(UUID playerId, String filmId)
    {
        return playerId != null
            && filmId != null
            && (filmId.equals(PLAYER_EDITING_FILM.get(playerId)) || filmId.equals(PLAYER_FILM_SCREEN.get(playerId)));
    }

    public static Set<String> getAllTrackedFilms()
    {
        Set<String> tracked = new LinkedHashSet<>();

        for (String film : PLAYER_EDITING_FILM.values())
        {
            if (film != null && !film.isEmpty())
            {
                tracked.add(film);
            }
        }

        for (String film : PLAYER_FILM_SCREEN.values())
        {
            if (film != null && !film.isEmpty())
            {
                tracked.add(film);
            }
        }

        return tracked;
    }

    public static void onPlayerBranchCheckout(MinecraftServer server, ServerPlayer player, String filmId, String branch)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        UUID playerId = player.getUUID();

        PLAYER_CURSORS.remove(playerId);
        PLAYER_REPLAY_SELECTIONS.remove(playerId);

        if (filmId.equals(PLAYER_EDITING_FILM.get(playerId)))
        {
            recordEditorEntry(filmId, playerId, branch);
        }

        if (server != null)
        {
            broadcastCursorSnapshot(server, filmId);
            broadcastFilmSelections(server);
            broadcastReplaySelections(server, filmId);
            CollabCommitNetwork.broadcastPlayerCommitPositions(server, filmId);
        }
    }

    public static void broadcastReplayFormLocks(MinecraftServer server)
    {
        for (ServerPlayer player : server.getPlayerList().getPlayers())
        {
            sendAllReplayFormLocksTo(player);
        }
    }

    private static void sendAllReplayFormLocksTo(ServerPlayer recipient)
    {
        FriendlyByteBuf out = new FriendlyByteBuf(Unpooled.buffer());

        out.writeInt(PLAYER_REPLAY_FORM_LOCKS.size());

        for (Map.Entry<UUID, String> entry : PLAYER_REPLAY_FORM_LOCKS.entrySet())
        {
            out.writeUUID(entry.getKey());
            out.writeUtf(entry.getValue());
        }

        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_REPLAY_FORM_LOCK, out);
    }

    private static void removeFromAllEntryOrders(UUID playerId)
    {
        for (LinkedHashSet<UUID> set : FILM_ENTRY_ORDER.values())
        {
            set.remove(playerId);
        }
    }

    private static String entryKey(String filmId, String branch)
    {
        return filmId + "|" + (branch == null || branch.isEmpty() ? CollabFilmBranchBridge.defaultBranch(filmId) : branch);
    }

    private static boolean sameBranch(String filmId, UUID a, UUID b, String expectedBranch)
    {
        String bBranch = CollabFilmBranchBridge.branchOf(filmId, b);

        return expectedBranch.equals(bBranch);
    }

    private CollabPresenceServer()
    {}
}

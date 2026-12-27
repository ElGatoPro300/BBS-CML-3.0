package mchorse.bbs_mod.collab.presence;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.film.CollabFilmBranchBridge;
import mchorse.bbs_mod.collab.film.CollabFilmLiveEdits;
import mchorse.bbs_mod.collab.film.CollabFilmWriteGuard;
import mchorse.bbs_mod.collab.film.ReplayStructureHelper;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.film.Film;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;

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

    public static void onPlayerJoin(MinecraftServer server, ServerPlayerEntity joining)
    {
        if (server == null || joining == null)
        {
            return;
        }

        UUID joinId = joining.getUuid();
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

    public static void onPlayerDisconnect(MinecraftServer server, ServerPlayerEntity player)
    {
        if (server == null || player == null)
        {
            return;
        }

        UUID playerId = player.getUuid();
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

    public static void handleCursorPosition(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();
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
            UUID playerId = player.getUuid();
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

    public static void handleFilmSelection(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();

        server.execute(() ->
        {
            UUID playerId = player.getUuid();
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

    public static void handleReplaySelection(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();
        int replayIndex = buf.readInt();

        server.execute(() ->
        {
            UUID playerId = player.getUuid();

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

    public static void handleReplayFormLock(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();
        int replayIndex = buf.readInt();

        server.execute(() ->
        {
            UUID playerId = player.getUuid();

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

    public static void handleReplaySwap(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();
        int from = buf.readInt();
        int to = buf.readInt();

        server.execute(() ->
        {
            String branch = CollabFilmBranchBridge.branchOf(filmId, player.getUuid());

            if (!CollabFilmWriteGuard.canWrite(player, filmId, branch))
            {
                return;
            }

            CollabFilmLiveEdits.moveReplay(filmId, branch, player.getUuid(), from, to);

            for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
            {
                if (other.getUuid().equals(player.getUuid()))
                {
                    continue;
                }

                if (!sameBranch(filmId, player.getUuid(), other.getUuid(), branch))
                {
                    continue;
                }

                PacketByteBuf out = PacketByteBufs.create();

                out.writeString(filmId);
                out.writeInt(from);
                out.writeInt(to);
                CollabFilmNetwork.send(other, CollabFilmNetwork.CLIENT_REPLAY_SWAP, out);
            }
        });
    }

    public static void handleFilmScreen(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        String filmId = buf.readString();

        server.execute(() ->
        {
            UUID playerId = player.getUuid();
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
                    for (ServerWorld world : server.getWorlds())
                    {
                        String worldKey = world.getRegistryKey().getValue().toString();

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
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            sendAllFilmSelectionsTo(player);
        }
    }

    public static void broadcastReplaySelections(MinecraftServer server, String filmId)
    {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            sendAllReplaySelectionsTo(player);
        }
    }

    public static void broadcastCursorSnapshot(MinecraftServer server, String filmId)
    {
        for (ServerPlayerEntity recipient : server.getPlayerManager().getPlayerList())
        {
            UUID recipientId = recipient.getUuid();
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

            PacketByteBuf out = PacketByteBufs.create();

            out.writeBoolean(true);
            out.writeInt(visible.size());

            for (Map.Entry<UUID, CollabPresenceTypes.ServerCursorState> entry : visible)
            {
                CollabPresenceTypes.ServerCursorState cursor = entry.getValue();
                List<Integer> selected = cursor.selectedIndices == null ? List.of() : cursor.selectedIndices;

                out.writeUuid(entry.getKey());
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

        for (ServerWorld world : server.getWorlds())
        {
            BBSMod.getActions().resetSession(world);
        }

        TRACKED_DAMAGE_WORLDS.clear();
    }

    private static void broadcastColor(MinecraftServer server, UUID playerId, int color)
    {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            sendColorTo(player, playerId, color);
        }
    }

    private static void sendColorTo(ServerPlayerEntity recipient, UUID playerId, int color)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeUuid(playerId);
        out.writeInt(color);
        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_PLAYER_COLOR, out);
    }

    private static void sendAllFilmSelectionsTo(ServerPlayerEntity recipient)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeInt(PLAYER_EDITING_FILM.size());

        for (Map.Entry<UUID, String> entry : PLAYER_EDITING_FILM.entrySet())
        {
            out.writeUuid(entry.getKey());
            out.writeString(entry.getValue());
        }

        CollabFilmNetwork.send(recipient, CollabFilmNetwork.CLIENT_FILM_SELECTIONS, out);
    }

    private static void sendAllReplaySelectionsTo(ServerPlayerEntity recipient)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeInt(PLAYER_REPLAY_SELECTIONS.size());

        for (Map.Entry<UUID, Integer> entry : PLAYER_REPLAY_SELECTIONS.entrySet())
        {
            out.writeUuid(entry.getKey());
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

    public static void onPlayerBranchCheckout(MinecraftServer server, ServerPlayerEntity player, String filmId, String branch)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        UUID playerId = player.getUuid();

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
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
        {
            sendAllReplayFormLocksTo(player);
        }
    }

    private static void sendAllReplayFormLocksTo(ServerPlayerEntity recipient)
    {
        PacketByteBuf out = PacketByteBufs.create();

        out.writeInt(PLAYER_REPLAY_FORM_LOCKS.size());

        for (Map.Entry<UUID, String> entry : PLAYER_REPLAY_FORM_LOCKS.entrySet())
        {
            out.writeUuid(entry.getKey());
            out.writeString(entry.getValue());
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

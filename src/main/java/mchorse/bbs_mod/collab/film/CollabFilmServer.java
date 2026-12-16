package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.coop.CoopSessionManager;
import mchorse.bbs_mod.collab.network.CollabCommitNetwork;
import mchorse.bbs_mod.collab.network.CollabFilmNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.permissions.BbsOpManager;
import mchorse.bbs_mod.collab.presence.CollabPresenceServer;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.settings.values.base.BaseValue;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Authoritative server coordinator for live film synchronization, debounced disk persistence,
 * active-editor snapshots, deletion tombstones, inventory sync, and recorded take merging.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class CollabFilmServer
{
    private static final long SAVE_DEBOUNCE_MS = 1000L;
    private static final long RECORDING_BASELINE_DEDUP_MS = 2000L;
    private static final RecordingTakes TAKES = new RecordingTakes();

    private static final Set<String> DELETED_FILMS = ConcurrentHashMap.newKeySet();
    private static final ConcurrentHashMap<String, Film> WORKING_FILMS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, MapType> LAST_SAVED_SNAPSHOTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, ScheduledFuture<?>> PENDING_SAVES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Long> RECORDING_BASELINE_TIMESTAMPS = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService SAVE_EXECUTOR = Executors.newSingleThreadScheduledExecutor((r) ->
    {
        Thread thread = new Thread(r, "BBS-Collab-Film-Save");

        thread.setDaemon(true);

        return thread;
    });

    public static boolean isFilmDeleted(String filmId)
    {
        return filmId != null && DELETED_FILMS.contains(filmId);
    }

    public static void unmarkFilmDeleted(String filmId)
    {
        if (filmId != null && !filmId.isEmpty())
        {
            DELETED_FILMS.remove(filmId);
        }
    }

    public static void markFilmDeleted(MinecraftServer server, String filmId, UUID actorId)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        DELETED_FILMS.add(filmId);
        clearFilmState(filmId);

        if (server != null)
        {
            broadcastFilmDeleted(server, filmId, actorId);
            CollabCommitNetwork.onFilmDeleted(server, filmId);
        }
    }

    public static void markFilmRenamed(MinecraftServer server, String from, String to, UUID actorId)
    {
        if (from == null || to == null || from.isEmpty() || to.isEmpty())
        {
            return;
        }

        DELETED_FILMS.remove(to);
        clearFilmState(from);

        if (server != null)
        {
            broadcastFilmRenamed(server, from, to, actorId);
            CollabCommitNetwork.onFilmRenamed(server, from, to);
        }
    }

    public static void broadcastFilmListChanged(MinecraftServer server, UUID excludePlayerId)
    {
        if (server == null)
        {
            return;
        }

        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
        {
            if (excludePlayerId != null && other.getUuid().equals(excludePlayerId))
            {
                continue;
            }

            CollabFilmNetwork.send(other, CollabFilmNetwork.CLIENT_FILM_LIST_CHANGED, PacketByteBufs.create());
        }
    }

    public static Film getWorkingFilm(String filmId, String branch)
    {
        String key = branchKey(filmId, branch);

        return WORKING_FILMS.computeIfAbsent(key, (k) -> CollabFilmBranchBridge.working(filmId, branch));
    }

    public static void applyBranchStateNow(MinecraftServer server, ServerPlayerEntity player, String filmId, String branch, MapType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null)
        {
            return;
        }

        String resolved = branch == null || branch.isEmpty() ? CollabFilmBranchBridge.defaultBranch(filmId) : branch;
        String key = branchKey(filmId, resolved);
        ScheduledFuture<?> pending = PENDING_SAVES.remove(key);

        if (pending != null)
        {
            pending.cancel(false);
        }

        if (player != null)
        {
            CollabPresenceServer.recordEditorEntry(filmId, player.getUuid(), resolved);
        }

        replaceWorkingFilmData(filmId, resolved, data);

        Film working = WORKING_FILMS.get(key);

        if (working != null)
        {
            CollabFilmBranchBridge.save(filmId, resolved, working);
        }

        LAST_SAVED_SNAPSHOTS.put(key, data);
    }

    public static void replaceWorkingFilmData(String filmId, String branch, MapType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null)
        {
            return;
        }

        String key = branchKey(filmId, branch);
        Film film = new Film();

        film.setId(filmId);
        film.fromData(data);
        WORKING_FILMS.put(key, film);
        CollabFilmBranchBridge.setWorking(filmId, branch, data);
    }

    public static void onAuthoritativeSave(String filmId, String branch, MapType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null)
        {
            return;
        }

        cancelPendingSave(filmId, branch);

        String key = branchKey(filmId, branch);
        MapType snapshot = data.copy().asMap();
        Film film = new Film();

        film.setId(filmId);
        film.fromData(snapshot);
        WORKING_FILMS.put(key, film);
        LAST_SAVED_SNAPSHOTS.put(key, snapshot);
        CollabFilmBranchBridge.syncWorkspace(filmId, branch, snapshot);
    }

    public static void cancelPendingSave(String filmId, String branch)
    {
        if (filmId == null || filmId.isEmpty())
        {
            return;
        }

        ScheduledFuture<?> pending = PENDING_SAVES.remove(branchKey(filmId, branch));

        if (pending != null)
        {
            pending.cancel(false);
        }
    }

    public static void scheduleFilmSave(MinecraftServer server, String filmId, String branch)
    {
        if (server == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String key = branchKey(filmId, branch);
        ScheduledFuture<?> existing = PENDING_SAVES.remove(key);

        if (existing != null)
        {
            existing.cancel(false);
        }

        ScheduledFuture<?> future = SAVE_EXECUTOR.schedule(() -> server.execute(() -> saveIfDirty(filmId, branch)), SAVE_DEBOUNCE_MS, TimeUnit.MILLISECONDS);

        PENDING_SAVES.put(key, future);
    }

    public static void flushPendingSaves(MinecraftServer server)
    {
        List<String> keys = new ArrayList<>(PENDING_SAVES.keySet());

        for (String key : keys)
        {
            ScheduledFuture<?> future = PENDING_SAVES.remove(key);

            if (future != null)
            {
                future.cancel(false);
            }

            int sep = key.indexOf('|');

            if (sep > 0)
            {
                saveIfDirty(key.substring(0, sep), key.substring(sep + 1));
            }
        }
    }

    public static void reset()
    {
        for (ScheduledFuture<?> future : PENDING_SAVES.values())
        {
            future.cancel(false);
        }

        PENDING_SAVES.clear();
        WORKING_FILMS.clear();
        LAST_SAVED_SNAPSHOTS.clear();
        DELETED_FILMS.clear();
        RECORDING_BASELINE_TIMESTAMPS.clear();
        TAKES.clear();
    }

    public static void handleFilmSaveSync(MinecraftServer server, ServerPlayerEntity player, byte[] bytes, String filmId, String sentBranch)
    {
        handleFilmSaveSync(server, player, bytes, filmId, sentBranch, false);
    }

    public static void handleFilmSaveSync(MinecraftServer server, ServerPlayerEntity player, byte[] bytes, String filmId, String sentBranch, boolean commitOnSave)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM) || bytes == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String branch = resolveBranch(filmId, player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWrite(player, filmId, branch))
        {
            return;
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        cancelPendingSave(filmId, branch);

        MapType incomingData = parsed.asMap();
        String key = branchKey(filmId, branch);
        Film stored = getWorkingFilm(filmId, branch);
        Film incoming = new Film();

        incoming.setId(filmId);
        incoming.fromData(incomingData);

        boolean hasOtherEditor = CollabPresenceServer.hasOtherEditor(player.getUuid(), filmId, branch);

        if (stored != null && hasOtherEditor)
        {
            ReplayStructureHelper.mergeFilms(stored, incoming, FormUtils::copy, incomingData.getMap(CollabPovMerge.BASE_KEY));
        }
        else
        {
            stored = incoming;
            WORKING_FILMS.put(key, stored);
        }

        MapType merged = stored.toData().asMap();

        CollabFilmBranchBridge.setWorking(filmId, branch, merged);
        CollabFilmBranchBridge.save(filmId, branch, stored);
        LAST_SAVED_SNAPSHOTS.put(key, merged.copy().asMap());

        if (commitOnSave)
        {
            CollabCommitNetwork.commitAfterSave(server, player, filmId, branch, merged);
        }

        broadcastFilmSaved(server, filmId, branch, merged, player.getUuid());
    }

    public static void handleFilmDataSync(MinecraftServer server, ServerPlayerEntity player, byte[] bytes, String filmId, List<String> path, String sentBranch)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM) || bytes == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String branch = resolveBranch(filmId, player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWrite(player, filmId, branch))
        {
            return;
        }

        Film film = getWorkingFilm(filmId, branch);

        if (film == null)
        {
            return;
        }

        BaseValue target = FilmPathResolver.resolveSyncTarget(film, path);
        boolean tracked = FilmPathResolver.isServerTracked(path);

        if (tracked && target != null)
        {
            BaseType decoded = DataStorageUtils.readFromBytes(bytes);

            if (decoded != null)
            {
                LAST_SAVED_SNAPSHOTS.computeIfAbsent(branchKey(filmId, branch), (k) -> film.toData().asMap());
                target.fromData(decoded);
                CollabFilmBranchBridge.setWorking(filmId, branch, film.toData().asMap());
                scheduleFilmSave(server, filmId, branch);
            }
        }

        broadcastFilmDataDelta(server, filmId, branch, path, bytes, player.getUuid());
    }

    /**
     * Whether nobody but the host of a world that is not a dedicated server can be editing films. The host loads them
     * from that server and saves them to it, so what it has open is never older than the copies the server keeps in
     * memory; those only follow full saves, and pushing one back would undo the edits made since.
     */
    public static boolean isSoloHost(MinecraftServer server)
    {
        return server != null && !server.isDedicated() && server.getPlayerManager().getPlayerList().size() <= 1;
    }

    public static void handleJoinRequest(MinecraftServer server, ServerPlayerEntity player, String filmId)
    {
        if (player == null || filmId == null || filmId.isEmpty())
        {
            return;
        }

        String branch = CollabFilmBranchBridge.branchOf(filmId, player.getUuid());

        CollabPresenceServer.recordEditorEntry(filmId, player.getUuid(), branch);
        CollabCommitNetwork.syncFilmBranchState(server, player, filmId);

        /* Sending a copy here would put an older film over the one the only editor has open */
        if (isSoloHost(server))
        {
            return;
        }

        UUID sourceId = CollabPresenceServer.findFilmSnapshotSource(filmId, player.getUuid(), branch);

        if (sourceId != null)
        {
            ServerPlayerEntity source = server.getPlayerManager().getPlayer(sourceId);

            if (source != null)
            {
                PacketByteBuf req = PacketByteBufs.create();

                req.writeUuid(player.getUuid());
                req.writeString(filmId);
                CollabFilmNetwork.send(source, CollabFilmNetwork.CLIENT_FILM_JOIN_SOURCE_REQUEST, req);

                return;
            }
        }

        Film stored = getWorkingFilm(filmId, branch);

        if (stored != null)
        {
            sendFullFilmTo(player, filmId, branch, stored.toData().asMap());
        }
    }

    public static void handleJoinSnapshot(MinecraftServer server, UUID targetPlayerId, String filmId, byte[] bytes)
    {
        if (targetPlayerId == null || filmId == null || filmId.isEmpty() || bytes == null)
        {
            return;
        }

        ServerPlayerEntity target = server.getPlayerManager().getPlayer(targetPlayerId);

        if (target == null)
        {
            return;
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        String branch = CollabFilmBranchBridge.branchOf(filmId, targetPlayerId);
        MapType snapshot = parsed.asMap();

        replaceWorkingFilmData(filmId, branch, snapshot);
        LAST_SAVED_SNAPSHOTS.put(branchKey(filmId, branch), snapshot);
        sendFullFilmTo(target, filmId, branch, snapshot);
    }

    public static void handleLeaveSnapshot(MinecraftServer server, ServerPlayerEntity player, String filmId, String sentBranch, byte[] bytes)
    {
        String branch = resolveBranch(filmId, player == null ? null : player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWrite(player, filmId, branch))
        {
            return;
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        MapType snapshot = parsed.asMap();

        replaceWorkingFilmData(filmId, branch, snapshot);
        saveNow(filmId, branch, snapshot);

        if (!CollabPresenceServer.hasOtherEditor(player.getUuid(), filmId, branch))
        {
            broadcastFilmSaved(server, filmId, branch, snapshot, null);
        }
    }

    public static void handleStructureSnapshot(MinecraftServer server, ServerPlayerEntity player, String filmId, String sentBranch, byte[] bytes)
    {
        String branch = resolveBranch(filmId, player == null ? null : player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWrite(player, filmId, branch))
        {
            return;
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        MapType snapshot = parsed.asMap();
        Film previous = getWorkingFilm(filmId, branch);
        Film incoming = new Film();

        incoming.setId(filmId);
        incoming.fromData(snapshot);
        CollabPresenceServer.remapReplaySelections(server, filmId, branch, previous, incoming);

        replaceWorkingFilmData(filmId, branch, snapshot);
        saveNow(filmId, branch, snapshot);
        broadcastFilmSaved(server, filmId, branch, snapshot, null);
    }

    public static void handleRecordingBaselineSnapshot(ServerPlayerEntity player, String filmId, String sentBranch, byte[] bytes)
    {
        if (filmId == null || filmId.isEmpty() || bytes == null)
        {
            return;
        }

        long now = System.currentTimeMillis();
        Long last = RECORDING_BASELINE_TIMESTAMPS.get(filmId);

        if (last != null && now - last < RECORDING_BASELINE_DEDUP_MS)
        {
            return;
        }

        String branch = resolveBranch(filmId, player == null ? null : player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWrite(player, filmId, branch, true))
        {
            return;
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        /* Another player is recording this film: its working film is not replaced with the one of this take, whose merge at the end finds its replay by uid */
        if (player != null && !TAKES.begin(filmId, player.getUuid(), now))
        {
            return;
        }

        RECORDING_BASELINE_TIMESTAMPS.put(filmId, now);

        MapType snapshot = parsed.asMap();

        replaceWorkingFilmData(filmId, branch, snapshot);
        saveNow(filmId, branch, snapshot);
    }

    public static void handleRecordingFinished(MinecraftServer server, ServerPlayerEntity player, String filmId, String sentBranch, int replayIndex, byte[] bytes)
    {
        String branch = resolveBranch(filmId, player == null ? null : player.getUuid(), sentBranch);

        if (branch == null || !CollabFilmWriteGuard.canWriteBase(player, filmId, true))
        {
            return;
        }

        if (player != null)
        {
            TAKES.end(filmId, player.getUuid());
        }

        BaseType parsed = DataStorageUtils.readFromBytes(bytes);

        if (parsed == null || !parsed.isMap())
        {
            return;
        }

        /* Coop takes submit while the branch is locked against single-player writes. */
        if (CoopSessionManager.onRecordingFinished(server, player, filmId, replayIndex, parsed.asMap()))
        {
            return;
        }

        if (CollabFilmWriteGuard.isExtraLocked(filmId, branch))
        {
            return;
        }

        Film film = getWorkingFilm(filmId, branch);

        if (film == null)
        {
            return;
        }

        List<Replay> replays = film.replays.getList();

        List<String> uids = new ArrayList<>();

        for (Replay replay : replays)
        {
            uids.add(replay.uid.get());
        }

        /* Other players may have added or removed replays since the take began: the replay is found by its uid, not by the index the client saw */
        int target = RecordingTakes.resolve(uids, replayIndex, parsed.asMap().getString("uid", ""));

        if (target < 0)
        {
            return;
        }

        ReplayStructureHelper.mergeReplayData(
            replays.get(target),
            parsed.asMap(),
            BBSMod.getFactoryActionClips(),
            null
        );

        /* The mobs that the take captured: the server has them only as they were when they were captured */
        RecordingMobs.merge(film, parsed.asMap().get(RecordingMobs.KEY), target);

        MapType savedData = film.toData().asMap();

        CollabFilmBranchBridge.setWorking(filmId, branch, savedData);
        saveNow(filmId, branch, savedData);
        broadcastFilmSaved(server, filmId, branch, savedData, null);
    }

    public static void handleFilmInventory(MinecraftServer server, ServerPlayerEntity player, PacketByteBuf buf)
    {
        if (!BbsOpManager.canEdit(player, BbsOpDomain.FILM))
        {
            return;
        }

        String filmId = buf.readString();

        server.execute(() ->
        {
            String branch = CollabFilmBranchBridge.branchOf(filmId, player.getUuid());

            if (!CollabFilmWriteGuard.canWrite(player, filmId, branch))
            {
                return;
            }

            Film film = getWorkingFilm(filmId, branch);

            if (film == null)
            {
                return;
            }

            List<ItemStack> stacks = new ArrayList<>();

            stacks.add(player.getInventory().getMainHandStack().copy());
            stacks.add(player.getOffHandStack().copy());
            stacks.add(player.getInventory().armor.get(3).copy());
            stacks.add(player.getInventory().armor.get(2).copy());
            stacks.add(player.getInventory().armor.get(1).copy());
            stacks.add(player.getInventory().armor.get(0).copy());

            film.inventory.setStacks(stacks);

            MapType saved = film.toData().asMap();

            CollabFilmBranchBridge.setWorking(filmId, branch, saved);
            saveNow(filmId, branch, saved);
            broadcastFilmSaved(server, filmId, branch, saved, null);
        });
    }

    public static void broadcastFilmDataDelta(MinecraftServer server, String filmId, String branch, List<String> path, byte[] bytes, UUID excludePlayerId)
    {
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
        {
            UUID otherId = other.getUuid();

            if (excludePlayerId != null && otherId.equals(excludePlayerId))
            {
                continue;
            }

            if (!filmId.equals(CollabPresenceServer.getEditingFilm(otherId)))
            {
                continue;
            }

            if (!branch.equals(CollabFilmBranchBridge.branchOf(filmId, otherId)))
            {
                continue;
            }

            CollabFilmNetwork.sendCompressed(other, CollabFilmNetwork.CLIENT_FILM_DATA_SYNC, bytes, (out) ->
            {
                out.writeString(filmId);
                out.writeString(branch);
                out.writeInt(path.size());

                for (String seg : path)
                {
                    out.writeString(seg);
                }
            });
        }
    }

    public static void broadcastFilmSaved(MinecraftServer server, String filmId, String branch, MapType data, UUID excludePlayerId)
    {
        if (server == null || filmId == null || data == null)
        {
            return;
        }

        byte[] bytes = DataStorageUtils.writeToBytes(data);

        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
        {
            UUID otherId = other.getUuid();

            if (excludePlayerId != null && otherId.equals(excludePlayerId))
            {
                continue;
            }

            if (!branch.equals(CollabFilmBranchBridge.branchOf(filmId, otherId)))
            {
                continue;
            }

            CollabFilmNetwork.sendCompressed(other, CollabFilmNetwork.CLIENT_FILM_SAVED_SYNC, bytes, (out) ->
            {
                out.writeString(filmId);
                out.writeString(branch);
            });
        }
    }

    public static void saveBranchDataNow(String filmId, String branch, MapType data)
    {
        if (filmId == null || filmId.isEmpty() || data == null)
        {
            return;
        }

        replaceWorkingFilmData(filmId, branch, data);
        saveNow(filmId, branch, data);
    }

    public static void mergeReplayInto(Replay target, MapType takeData)
    {
        ReplayStructureHelper.mergeReplayData(
            target,
            takeData,
            BBSMod.getFactoryActionClips(),
            null
        );
    }

    public static void commitCoopMerge(MinecraftServer server, String filmId, String branch, Film film, Collection<UUID> participants)
    {
        if (server == null || filmId == null || film == null)
        {
            return;
        }

        MapType filmData = film.toData().asMap();

        CollabFilmBranchBridge.setWorking(filmId, branch, filmData);
        saveNow(filmId, branch, filmData);

        if (participants != null)
        {
            for (UUID uuid : participants)
            {
                ServerPlayerEntity p = server.getPlayerManager().getPlayer(uuid);

                if (p != null)
                {
                    sendFullFilmTo(p, filmId, branch, filmData);
                }
            }
        }

        broadcastFilmSaved(server, filmId, branch, filmData, null);
    }

    private static void sendFullFilmTo(ServerPlayerEntity recipient, String filmId, String branch, MapType data)
    {
        if (recipient == null || data == null)
        {
            return;
        }

        byte[] bytes = DataStorageUtils.writeToBytes(data);

        CollabFilmNetwork.sendCompressed(recipient, CollabFilmNetwork.CLIENT_FILM_SAVED_SYNC, bytes, (out) ->
        {
            out.writeString(filmId);
            out.writeString(branch);
        });
    }

    private static void broadcastFilmDeleted(MinecraftServer server, String filmId, UUID actorId)
    {
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
        {
            if (actorId != null && other.getUuid().equals(actorId))
            {
                continue;
            }

            PacketByteBuf out = PacketByteBufs.create();

            out.writeString(filmId);
            CollabFilmNetwork.send(other, CollabFilmNetwork.CLIENT_FILM_DELETED, out);
        }
    }

    private static void broadcastFilmRenamed(MinecraftServer server, String from, String to, UUID actorId)
    {
        for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList())
        {
            if (actorId != null && other.getUuid().equals(actorId))
            {
                continue;
            }

            PacketByteBuf out = PacketByteBufs.create();

            out.writeString(from);
            out.writeString(to);
            CollabFilmNetwork.send(other, CollabFilmNetwork.CLIENT_FILM_RENAMED, out);
        }
    }

    private static void saveIfDirty(String filmId, String branch)
    {
        String key = branchKey(filmId, branch);
        Film film = WORKING_FILMS.get(key);

        if (film == null || isFilmDeleted(filmId))
        {
            return;
        }

        MapType current = film.toData().asMap();
        MapType prev = LAST_SAVED_SNAPSHOTS.get(key);

        if (prev != null && prev.equals(current))
        {
            return;
        }

        saveNow(filmId, branch, current);
    }

    private static void saveNow(String filmId, String branch, MapType data)
    {
        if (isFilmDeleted(filmId) || data == null)
        {
            return;
        }

        cancelPendingSave(filmId, branch);

        String key = branchKey(filmId, branch);
        MapType snapshot = data.copy().asMap();
        Film film = WORKING_FILMS.computeIfAbsent(key, (k) ->
        {
            Film f = new Film();

            f.setId(filmId);

            return f;
        });

        film.fromData(snapshot);
        CollabFilmBranchBridge.save(filmId, branch, film);
        LAST_SAVED_SNAPSHOTS.put(key, snapshot);
    }

    private static void clearFilmState(String filmId)
    {
        String prefix = filmId + "|";

        for (String key : new ArrayList<>(PENDING_SAVES.keySet()))
        {
            if (key.startsWith(prefix))
            {
                ScheduledFuture<?> f = PENDING_SAVES.remove(key);

                if (f != null)
                {
                    f.cancel(false);
                }
            }
        }

        WORKING_FILMS.keySet().removeIf((k) -> k.startsWith(prefix));
        LAST_SAVED_SNAPSHOTS.keySet().removeIf((k) -> k.startsWith(prefix));
    }

    private static String resolveBranch(String filmId, UUID playerId, String sentBranch)
    {
        String actual = CollabFilmBranchBridge.branchOf(filmId, playerId);

        if (sentBranch != null && !sentBranch.isEmpty() && !sentBranch.equals(actual))
        {
            return null;
        }

        return actual;
    }

    private static String branchKey(String filmId, String branch)
    {
        return filmId + "|" + (branch == null || branch.isEmpty() ? CollabFilmBranchBridge.defaultBranch(filmId) : branch);
    }

    private CollabFilmServer()
    {}
}

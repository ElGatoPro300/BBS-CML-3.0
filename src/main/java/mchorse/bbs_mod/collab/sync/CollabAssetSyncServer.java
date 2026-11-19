package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.behaviors.BehaviorEntry;
import mchorse.bbs_mod.collab.behaviors.BehaviorLogManager;
import mchorse.bbs_mod.collab.behaviors.BehaviorType;
import mchorse.bbs_mod.collab.locks.AssetLockManager;
import mchorse.bbs_mod.collab.locks.AssetLockType;
import mchorse.bbs_mod.collab.locks.AssetTombstones;
import mchorse.bbs_mod.collab.network.AssetEgressBudget;
import mchorse.bbs_mod.collab.network.CollabAssetNetwork;
import mchorse.bbs_mod.collab.network.ServerCrusherPool;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.collab.utils.ModelPathUtils;
import mchorse.bbs_mod.data.DataStorageUtils;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;

import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;

/**
 * Server-side collab asset coordinator: manifest hashing, sliced egress with global
 * bandwidth budget, peer inventories, and model deletion approvals.
 */
public final class CollabAssetSyncServer
{
    static final AssetHashCache HASH_CACHE = new AssetHashCache();
    static final AtomicLong MANIFEST_VERSION = new AtomicLong(1L);
    static final ConcurrentHashMap<UUID, Boolean> RECEIVE_PUSH = new ConcurrentHashMap<>();
    static final ConcurrentHashMap<UUID, Map<String, String>> OWNED_ASSETS = new ConcurrentHashMap<>();

    static final ExecutorService IO_EXECUTOR = Executors.newSingleThreadExecutor((r) ->
    {
        Thread t = new Thread(r, "BBSCollab-ServerAssetIO");

        t.setDaemon(true);

        return t;
    });

    static final ExecutorService WRITE_EXECUTOR = Executors.newSingleThreadExecutor((r) ->
    {
        Thread t = new Thread(r, "BBSCollab-ServerAssetWrite");

        t.setDaemon(true);

        return t;
    });

    private static final long BEHAVIOR_DEBOUNCE_MS = 2500L;
    private static final ConcurrentHashMap<UUID, SendQueue> SEND_QUEUES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<UUID, PendingBehaviorBatch> PENDING_BEHAVIORS = new ConcurrentHashMap<>();

    private static final ScheduledExecutorService SCHEDULER = Executors.newSingleThreadScheduledExecutor((r) ->
    {
        Thread t = new Thread(r, "BBSCollab-ServerScheduler");

        t.setDaemon(true);

        return t;
    });

    private CollabAssetSyncServer()
    {}

    public static void onServerStarted()
    {
        resetState();
        CollabAssetUploadServer.purgeStaleTemps();
    }

    public static void onServerStopped()
    {
        resetState();
    }

    public static void onPlayerJoin(ServerPlayerEntity player)
    {
        if (player != null)
        {
            CollabAssetNetwork.sendServerLimits(player, getServerAssetMaxMb());
        }
    }

    public static void onPlayerDisconnect(ServerPlayerEntity player)
    {
        if (player == null)
        {
            return;
        }

        UUID id = player.getUuid();

        RECEIVE_PUSH.remove(id);
        OWNED_ASSETS.remove(id);
        SEND_QUEUES.remove(id);
        ServerCrusherPool.remove(id);
        CollabAssetUploadServer.purgePlayer(id);
    }

    public static void handleSyncPref(ServerPlayerEntity player, boolean receive)
    {
        if (player != null)
        {
            RECEIVE_PUSH.put(player.getUuid(), receive);
        }
    }

    public static void handleAssetResync(MinecraftServer server, ServerPlayerEntity player, long clientVersion)
    {
        if (server == null || player == null)
        {
            return;
        }

        long version = MANIFEST_VERSION.get();

        if (clientVersion > 0L && clientVersion == version)
        {
            server.execute(() ->
            {
                if (!player.isDisconnected())
                {
                    CollabAssetNetwork.sendServerLimits(player, getServerAssetMaxMb());
                    CollabAssetNetwork.sendAssetManifest(player, new MapType(), true, version);
                }
            });

            return;
        }

        IO_EXECUTOR.execute(() ->
        {
            MapType payload = buildManifestPayload();
            long latestVersion = MANIFEST_VERSION.get();

            server.execute(() ->
            {
                if (!player.isDisconnected())
                {
                    CollabAssetNetwork.sendServerLimits(player, getServerAssetMaxMb());
                    CollabAssetNetwork.sendAssetManifest(player, payload, false, latestVersion);
                }
            });
        });
    }

    public static void handleAssetRequest(MinecraftServer server, ServerPlayerEntity player, List<String> paths)
    {
        if (server == null || player == null || paths == null || paths.isEmpty())
        {
            return;
        }

        List<String> accepted = new ArrayList<>();

        for (String rel : paths)
        {
            if (AssetPaths.isSafeRelative(rel) && !AssetPaths.isTransferTemp(rel))
            {
                accepted.add(rel);
            }
        }

        if (accepted.isEmpty())
        {
            return;
        }

        SendQueue queue = SEND_QUEUES.computeIfAbsent(player.getUuid(), (id) -> new SendQueue());

        queue.enqueue(accepted);

        if (queue.draining.compareAndSet(false, true))
        {
            IO_EXECUTOR.execute(() -> drainSendQueue(server, player, queue));
        }

        List<String> logItems = filterLoggableModels(accepted);

        if (!logItems.isEmpty())
        {
            server.execute(() -> recordBehaviorDebounced(server, player, BehaviorType.DOWNLOAD.id, BehaviorType.SUB_DOWNLOAD_MODELS, logItems));
        }
    }

    public static void handleAssetUpload(MinecraftServer server, ServerPlayerEntity player, byte[] slice, PacketByteBuf header)
    {
        CollabAssetUploadServer.handleUpload(server, player, slice, header);
    }

    public static void handleAssetReport(MinecraftServer server, ServerPlayerEntity player, byte[] bytes, boolean delta)
    {
        if (server == null || player == null || bytes == null)
        {
            return;
        }

        try
        {
            BaseType data = DataStorageUtils.readFromBytes(bytes);

            if (data == null || !data.isMap())
            {
                return;
            }

            MapType map = data.asMap();
            Map<String, String> updates = new HashMap<>();
            List<String> removals = new ArrayList<>();

            for (String key : map.keys())
            {
                String sha1 = map.getString(key);

                if (delta && (sha1 == null || sha1.isEmpty()))
                {
                    removals.add(key);
                }
                else
                {
                    updates.put(key, sha1);
                }
            }

            server.execute(() ->
            {
                UUID id = player.getUuid();

                if (!delta)
                {
                    OWNED_ASSETS.put(id, updates);

                    return;
                }

                Map<String, String> current = OWNED_ASSETS.computeIfAbsent(id, (k) -> new HashMap<>());

                current.putAll(updates);

                for (String key : removals)
                {
                    current.remove(key);
                }
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    public static void handleModelDeleteRequest(MinecraftServer server, ServerPlayerEntity player, String modelId)
    {
        if (server == null || player == null || modelId == null || modelId.isEmpty() || modelId.contains(".."))
        {
            return;
        }

        if (!AssetLockManager.canEdit(player, AssetLockType.MODEL, modelId) || BehaviorLogManager.hasPendingRequest(modelId))
        {
            return;
        }

        Map<String, String> extra = new HashMap<>();

        extra.put("status", "pending");
        BehaviorLogManager.record(player, BehaviorType.OTHER.id, BehaviorType.SUB_REQUEST_MODEL_DELETE, modelId, null, extra);
    }

    public static void handleModelDeleteDecision(MinecraftServer server, ServerPlayerEntity player, long entryId, boolean approve)
    {
        if (server == null || player == null || !BehaviorLogManager.isManager(server, player))
        {
            return;
        }

        BehaviorEntry entry = BehaviorLogManager.find(entryId);

        if (entry == null || entry.type != BehaviorType.OTHER.id || entry.subType != BehaviorType.SUB_REQUEST_MODEL_DELETE)
        {
            return;
        }

        String status = entry.extra.get("status");

        if ("approved".equals(status) || "denied".equals(status))
        {
            return;
        }

        entry.extra.put("status", approve ? "approved" : "denied");
        entry.extra.put("decidedBy", player.getName().getString());
        entry.extra.put("decidedAt", Long.toString(System.currentTimeMillis()));
        BehaviorLogManager.bump();

        if (approve && entry.target != null && !entry.target.isEmpty())
        {
            deleteServerModel(server, entry.target);
        }
    }

    public static void deleteServerModel(MinecraftServer server, String modelId)
    {
        if (modelId == null || modelId.isEmpty() || modelId.contains(".."))
        {
            return;
        }

        AssetTombstones.markDeleted(modelId);

        Path modelPath = AssetPaths.resolveSafeDelete(BBSMod.getAssetsFolder(), "models/" + modelId);

        if (modelPath != null && Files.exists(modelPath))
        {
            deleteRecursively(modelPath);
        }

        MANIFEST_VERSION.incrementAndGet();

        if (server != null)
        {
            for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList())
            {
                CollabAssetNetwork.sendModelDeleted(player, modelId);
                CollabAssetNetwork.sendAssetsChanged(player);
            }
        }
    }

    static String getOwnedSha1(UUID playerId, String relPath)
    {
        Map<String, String> owned = OWNED_ASSETS.get(playerId);

        return owned == null ? null : owned.get(relPath);
    }

    static void recordBehaviorDebounced(MinecraftServer server, ServerPlayerEntity player, int type, int subType, List<String> items)
    {
        UUID id = player.getUuid();
        PendingBehaviorBatch batch = PENDING_BEHAVIORS.computeIfAbsent(id, (k) -> new PendingBehaviorBatch(player));

        batch.add(type, subType, items);

        if (batch.future != null)
        {
            batch.future.cancel(false);
        }

        batch.future = SCHEDULER.schedule(() -> server.execute(() -> flushBehaviorBatch(id)), BEHAVIOR_DEBOUNCE_MS, TimeUnit.MILLISECONDS);
    }

    static long getMaxAssetBytes()
    {
        int mb = getServerAssetMaxMb();

        return mb <= 0 ? 0L : mb * 1024L * 1024L;
    }

    private static MapType buildManifestPayload()
    {
        MapType payload = new MapType();
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || !assetsFolder.exists())
        {
            return payload;
        }

        Path root = assetsFolder.toPath();

        try (Stream<Path> walk = Files.walk(root))
        {
            walk.filter(Files::isRegularFile).forEach((p) ->
            {
                try
                {
                    String rel = root.relativize(p).toString().replace(File.separator, "/");

                    if (!AssetPaths.isPublishable(rel))
                    {
                        return;
                    }

                    MapType entry = new MapType();

                    entry.putString("sha1", HASH_CACHE.getSha1(p));
                    entry.putLong("size", Files.size(p));
                    entry.putLong("mtime", Files.getLastModifiedTime(p).toMillis());
                    payload.put(rel, entry);
                }
                catch (Exception ignored)
                {}
            });
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }

        return payload;
    }

    private static void drainSendQueue(MinecraftServer server, ServerPlayerEntity player, SendQueue queue)
    {
        try
        {
            File assetsFolder = BBSMod.getAssetsFolder();

            if (assetsFolder == null || !assetsFolder.exists())
            {
                return;
            }

            long batchBytes = getSendBatchBytes();
            long intervalMs = getSendIntervalMs();
            long maxBytes = getMaxAssetBytes();

            while (!player.isDisconnected())
            {
                String rel = queue.poll();

                if (rel == null)
                {
                    break;
                }

                sendOneFile(server, player, assetsFolder, rel, batchBytes, intervalMs, maxBytes);
            }
        }
        finally
        {
            queue.draining.set(false);

            if (!queue.isEmpty() && !player.isDisconnected() && queue.draining.compareAndSet(false, true))
            {
                IO_EXECUTOR.execute(() -> drainSendQueue(server, player, queue));
            }
        }
    }

    private static void sendOneFile(MinecraftServer server, ServerPlayerEntity player, File assetsFolder, String rel, long batchBytes, long intervalMs, long maxBytes)
    {
        File file = AssetPaths.resolveExistingFile(assetsFolder, rel);

        if (file == null || (maxBytes > 0L && file.length() > maxBytes))
        {
            return;
        }

        try
        {
            Path path = file.toPath();
            long size = file.length();
            String sha1 = HASH_CACHE.getSha1(path);
            long mtime = Files.getLastModifiedTime(path).toMillis();
            int totalSlices = (int) Math.max(1L, (size + batchBytes - 1L) / batchBytes);
            int egressKbps = BBSSettings.assetEgressKbps == null ? 0 : BBSSettings.assetEgressKbps.get();

            try (FileChannel channel = FileChannel.open(path, StandardOpenOption.READ))
            {
                for (int seq = 0; seq < totalSlices && !player.isDisconnected(); seq++)
                {
                    long offset = seq * batchBytes;
                    int len = (int) Math.min(batchBytes, size - offset);
                    ByteBuffer bb = ByteBuffer.allocate(len);

                    while (bb.hasRemaining())
                    {
                        int read = channel.read(bb, offset + bb.position());

                        if (read < 0)
                        {
                            break;
                        }
                    }

                    byte[] slice = bb.array();
                    int fSeq = seq;

                    AssetEgressBudget.throttle(slice.length);
                    server.execute(() ->
                    {
                        if (!player.isDisconnected())
                        {
                            CollabAssetNetwork.sendAssetFileSlice(player, slice, (out) ->
                            {
                                out.writeString(rel);
                                out.writeBoolean(false);
                                out.writeInt(fSeq);
                                out.writeInt(totalSlices);
                                out.writeLong(size);
                                out.writeString(sha1);
                                out.writeLong(mtime);
                            });
                        }
                    });

                    if (seq < totalSlices - 1 && intervalMs > 0L && egressKbps <= 0)
                    {
                        Thread.sleep(Math.min(intervalMs, 50L));
                    }
                }
            }
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        catch (Exception ignored)
        {}
    }

    private static void flushBehaviorBatch(UUID playerId)
    {
        PendingBehaviorBatch batch = PENDING_BEHAVIORS.remove(playerId);

        if (batch == null)
        {
            return;
        }

        flushBehaviorList(batch.player, BehaviorType.DOWNLOAD.id, BehaviorType.SUB_DOWNLOAD_MODELS, batch.downloads);
        flushBehaviorList(batch.player, BehaviorType.UPLOAD.id, BehaviorType.SUB_UPLOAD_MODELS, batch.uploads);
    }

    private static void flushBehaviorList(ServerPlayerEntity player, int type, int subType, Set<String> items)
    {
        if (items.isEmpty())
        {
            return;
        }

        List<String> list = new ArrayList<>(items);

        BehaviorLogManager.record(player, type, subType, list.get(0), list, null);
    }

    private static List<String> filterLoggableModels(List<String> paths)
    {
        LinkedHashSet<String> models = new LinkedHashSet<>();

        for (String rel : paths)
        {
            if (rel.startsWith("models/") && !ModelPathUtils.isSkinPath(rel))
            {
                String id = ModelPathUtils.extractModelId(rel);

                if (id != null && !id.isEmpty())
                {
                    models.add(id);
                }
            }
        }

        return new ArrayList<>(models);
    }

    private static void resetState()
    {
        RECEIVE_PUSH.clear();
        OWNED_ASSETS.clear();
        SEND_QUEUES.clear();
        PENDING_BEHAVIORS.clear();
        CollabAssetUploadServer.reset();
        HASH_CACHE.clear();
        AssetEgressBudget.reset();
        MANIFEST_VERSION.set(1L);
    }

    private static int getServerAssetMaxMb()
    {
        return BBSSettings.assetSyncMaxMb == null ? 256 : Math.max(0, BBSSettings.assetSyncMaxMb.get());
    }

    private static long getSendBatchBytes()
    {
        int kb = BBSSettings.assetSendBatchKb == null ? 1024 : Math.max(30, BBSSettings.assetSendBatchKb.get());

        return kb * 1024L;
    }

    private static long getSendIntervalMs()
    {
        return BBSSettings.assetSendIntervalMs == null ? 10L : Math.max(0L, BBSSettings.assetSendIntervalMs.get());
    }

    private static void deleteRecursively(Path root)
    {
        try
        {
            Files.walkFileTree(root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException
                {
                    Files.deleteIfExists(file);

                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException
                {
                    Files.deleteIfExists(dir);

                    return FileVisitResult.CONTINUE;
                }
            });
        }
        catch (Exception ignored)
        {}
    }

    private static final class SendQueue
    {
        final Queue<String> pending = new ArrayDeque<>();
        final Set<String> queued = new HashSet<>();
        final AtomicBoolean draining = new AtomicBoolean(false);

        synchronized void enqueue(List<String> items)
        {
            for (String item : items)
            {
                if (this.queued.add(item))
                {
                    this.pending.add(item);
                }
            }
        }

        synchronized String poll()
        {
            String next = this.pending.poll();

            if (next != null)
            {
                this.queued.remove(next);
            }

            return next;
        }

        synchronized boolean isEmpty()
        {
            return this.pending.isEmpty();
        }
    }

    private static final class PendingBehaviorBatch
    {
        final ServerPlayerEntity player;
        final Set<String> downloads = new LinkedHashSet<>();
        final Set<String> uploads = new LinkedHashSet<>();
        ScheduledFuture<?> future;

        PendingBehaviorBatch(ServerPlayerEntity player)
        {
            this.player = player;
        }

        void add(int type, int subType, List<String> items)
        {
            if (items == null)
            {
                return;
            }

            if (type == BehaviorType.DOWNLOAD.id && subType == BehaviorType.SUB_DOWNLOAD_MODELS)
            {
                this.downloads.addAll(items);
            }
            else if (type == BehaviorType.UPLOAD.id && subType == BehaviorType.SUB_UPLOAD_MODELS)
            {
                this.uploads.addAll(items);
            }
        }
    }
}

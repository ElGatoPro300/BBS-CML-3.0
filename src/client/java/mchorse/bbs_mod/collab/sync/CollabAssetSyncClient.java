package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabAssetClientNetwork;
import mchorse.bbs_mod.collab.permissions.BbsOpClientState;
import mchorse.bbs_mod.collab.permissions.BbsOpDomain;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.collab.utils.ModelPathUtils;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.network.ClientNetwork;

import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Client-side collab asset sync coordinator: manifest/hint diffing, oversized and local-only
 * model detection, manual resync/upload triggers, and local model cleanup.
 */
public final class CollabAssetSyncClient
{
    static final AssetHashCache HASH_CACHE = new AssetHashCache();

    private static final int MODE_NORMAL = 0;
    private static final int MODE_DOWNLOAD_ONLY = 1;
    private static final int MODE_UPLOAD_ONLY = 2;
    private static final int REQUEST_CHUNK_SIZE = 128;

    private static final byte[] PLACEHOLDER_PNG = new byte[]
    {
        (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52,
        0x00, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x01,
        0x08, 0x06, 0x00, 0x00, 0x00, 0x1F, 0x15, (byte) 0xC4,
        (byte) 0x89, 0x00, 0x00, 0x00, 0x0A, 0x49, 0x44, 0x41,
        0x54, 0x78, (byte) 0x9C, 0x63, 0x00, 0x01, 0x00, 0x00,
        0x05, 0x00, 0x01, 0x0D, 0x0A, 0x2D, (byte) 0xB4, 0x00,
        0x00, 0x00, 0x00, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE,
        0x42, 0x60, (byte) 0x82
    };

    private static final Set<String> TOO_LARGE_MODELS = ConcurrentHashMap.newKeySet();
    private static final Set<String> LOCAL_ONLY_MODELS = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> LAST_SERVER_SHA1 = new HashMap<>();
    private static final Map<String, Long> LAST_SERVER_SIZE = new HashMap<>();
    private static final Map<String, Long> LAST_SERVER_MTIME = new HashMap<>();
    private static final Object MANIFEST_LOCK = new Object();
    private static final AtomicBoolean RELOAD_QUEUED = new AtomicBoolean(false);

    private static volatile boolean connected;
    private static volatile int serverAssetMaxMb = -1;
    private static volatile long lastManifestVersion = -1L;
    private static volatile int resyncMode = MODE_NORMAL;
    private static volatile long lastAutoSyncAt;

    private CollabAssetSyncClient()
    {}

    public static boolean isConnected()
    {
        return connected && ClientNetwork.isIsBBSModOnServer();
    }

    public static boolean isTooLargeModel(String modelId)
    {
        return modelId != null && TOO_LARGE_MODELS.contains(modelId);
    }

    public static boolean isLocalOnlyModel(String modelId)
    {
        return modelId != null && LOCAL_ONLY_MODELS.contains(modelId);
    }

    public static void onServerReady()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null || client.isIntegratedServerRunning())
        {
            connected = false;

            return;
        }

        HASH_CACHE.setPersistFile(new File(FabricLoader.getInstance().getConfigDir().toFile(), "bbs/asset_hash_cache.txt"));
        connected = true;
        CollabAssetUploadClient.reset();
        CollabAssetDownloadWriter.reset();
        CollabAssetDownloadWriter.purgeStaleTemps();
        sendSyncPref();
        resyncMode = MODE_NORMAL;
        AssetSyncTracker.beginScan();
        CollabAssetClientNetwork.sendManifestVersionQuery(lastManifestVersion);
        AssetAutoSyncWatcher.ensureStarted();
    }

    public static void reset()
    {
        connected = false;
        serverAssetMaxMb = -1;
        lastManifestVersion = -1L;
        resyncMode = MODE_NORMAL;
        TOO_LARGE_MODELS.clear();
        LOCAL_ONLY_MODELS.clear();
        CollabAssetDownloadWriter.reset();
        CollabAssetUploadClient.reset();
        OversizedAssets.clear();
        AssetSyncTracker.reset();
        SelfWriteGuard.clear();
        AssetAutoSyncWatcher.clearPending();
        HASH_CACHE.saveIfDirty();
        HASH_CACHE.clear();

        synchronized (MANIFEST_LOCK)
        {
            LAST_SERVER_SHA1.clear();
            LAST_SERVER_SIZE.clear();
            LAST_SERVER_MTIME.clear();
        }
    }

    public static void requestModelResync()
    {
        if (!isConnected())
        {
            return;
        }

        resyncMode = MODE_DOWNLOAD_ONLY;
        AssetSyncTracker.beginScan();
        CollabAssetClientNetwork.sendManifestVersionQuery(lastManifestVersion);
    }

    public static void forceUploadModels()
    {
        if (!isConnected())
        {
            return;
        }

        resyncMode = MODE_UPLOAD_ONLY;
        AssetSyncTracker.beginScan();
        CollabAssetClientNetwork.sendManifestVersionQuery(lastManifestVersion);
    }

    public static void autoSync()
    {
        if (!isConnected())
        {
            return;
        }

        long now = System.currentTimeMillis();

        if (now - lastAutoSyncAt < getAutoSyncCooldownMs())
        {
            return;
        }

        lastAutoSyncAt = now;
        resyncMode = MODE_NORMAL;
        AssetSyncTracker.beginScan();
        CollabAssetClientNetwork.sendManifestVersionQuery(lastManifestVersion);
    }

    public static void sendSyncPref()
    {
        boolean receive = BBSSettings.assetSyncReceive == null || BBSSettings.assetSyncReceive.get();

        CollabAssetClientNetwork.sendSyncPref(receive);
    }

    public static void handleServerLimits(MinecraftClient client, int maxMb)
    {
        serverAssetMaxMb = maxMb;
    }

    public static void handleAssetsChanged(MinecraftClient client)
    {
        if (isConnected())
        {
            autoSync();
        }
    }

    public static void handleManifest(MinecraftClient client, MapType payload, boolean unchanged, long version)
    {
        final int mode = resyncMode;

        resyncMode = MODE_NORMAL;

        Thread worker = new Thread(() -> processManifestDiff(client, payload, unchanged, version, mode), "BBSCollab-ManifestDiff");

        worker.setDaemon(true);
        worker.start();
    }

    public static void handleAssetHint(MinecraftClient client, MapType hintPayload)
    {
        if (BBSSettings.assetSyncDownload != null && !BBSSettings.assetSyncDownload.get())
        {
            return;
        }

        if (BBSSettings.assetSyncReceive != null && !BBSSettings.assetSyncReceive.get())
        {
            return;
        }

        Thread worker = new Thread(() -> processHintDiff(client, hintPayload), "BBSCollab-HintDiff");

        worker.setDaemon(true);
        worker.start();
    }

    public static void handleAssetFileSlice(MinecraftClient client, String relPath, boolean isPush, int seq, int totalSlices, long totalSize, String expectedSha1, long serverMtime, byte[] slice)
    {
        if (AssetPaths.isSafeRelative(relPath) && !AssetPaths.isTransferTemp(relPath))
        {
            CollabAssetDownloadWriter.enqueueSlice(client, relPath, isPush, seq, totalSlices, totalSize, expectedSha1, serverMtime, slice);
        }
    }

    public static void handleModelDeleted(MinecraftClient client, String modelId)
    {
        client.execute(() -> deleteLocalModelFolder(modelId));
    }

    public static boolean deleteLocalModelFolder(String modelId)
    {
        if (modelId == null || modelId.isEmpty() || modelId.contains(".."))
        {
            return false;
        }

        Path safeDir = AssetPaths.resolveSafeDelete(BBSMod.getAssetsFolder(), "models/" + modelId);

        if (safeDir == null)
        {
            return false;
        }

        boolean ok = true;

        if (Files.exists(safeDir))
        {
            try
            {
                Files.walkFileTree(safeDir, new SimpleFileVisitor<>()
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
            catch (Exception e)
            {
                ok = false;
            }
        }

        LOCAL_ONLY_MODELS.remove(modelId);
        scheduleAssetReload(MinecraftClient.getInstance());

        return ok;
    }

    static long getLastServerMtime(String relPath)
    {
        synchronized (MANIFEST_LOCK)
        {
            return LAST_SERVER_MTIME.getOrDefault(relPath, 0L);
        }
    }

    static void requestChunksOnMain(MinecraftClient client, List<String> paths)
    {
        if (client == null || paths == null || paths.isEmpty())
        {
            return;
        }

        client.execute(() ->
        {
            for (int i = 0; i < paths.size(); i += REQUEST_CHUNK_SIZE)
            {
                CollabAssetClientNetwork.sendAssetRequest(paths.subList(i, Math.min(paths.size(), i + REQUEST_CHUNK_SIZE)));
            }
        });
    }

    static void scheduleAssetReload(MinecraftClient client)
    {
        if (client == null || !RELOAD_QUEUED.compareAndSet(false, true))
        {
            return;
        }

        client.execute(() ->
        {
            RELOAD_QUEUED.set(false);
            BBSModClient.getTextures().delete();
            BBSModClient.getModels().reload();
            BBSModClient.getSounds().deleteSounds();
            BBSModClient.getFormCategories().setup();
        });
    }

    private static void processManifestDiff(MinecraftClient client, MapType payload, boolean unchanged, long version, int mode)
    {
        Map<String, String> serverSha1 = new HashMap<>();
        Map<String, Long> serverSizes = new HashMap<>();
        Map<String, Long> serverMtimes = new HashMap<>();

        synchronized (MANIFEST_LOCK)
        {
            if (unchanged && !LAST_SERVER_SHA1.isEmpty())
            {
                serverSha1.putAll(LAST_SERVER_SHA1);
                serverSizes.putAll(LAST_SERVER_SIZE);
                serverMtimes.putAll(LAST_SERVER_MTIME);
            }
            else
            {
                for (String key : payload.keys())
                {
                    if (!AssetPaths.isPublishable(key))
                    {
                        continue;
                    }

                    MapType entry = payload.getMap(key);

                    serverSha1.put(key, entry.getString("sha1"));
                    serverSizes.put(key, entry.getLong("size"));
                    serverMtimes.put(key, entry.getLong("mtime"));
                }

                LAST_SERVER_SHA1.clear();
                LAST_SERVER_SHA1.putAll(serverSha1);
                LAST_SERVER_SIZE.clear();
                LAST_SERVER_SIZE.putAll(serverSizes);
                LAST_SERVER_MTIME.clear();
                LAST_SERVER_MTIME.putAll(serverMtimes);
                lastManifestVersion = version;
            }
        }

        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || (!assetsFolder.exists() && !assetsFolder.mkdirs()))
        {
            AssetSyncTracker.abort();

            return;
        }

        long maxBytes = effectiveMaxAssetBytes();
        boolean doDownload = mode != MODE_UPLOAD_ONLY && (BBSSettings.assetSyncDownload == null || BBSSettings.assetSyncDownload.get());
        boolean doUpload = mode != MODE_DOWNLOAD_ONLY && (BBSSettings.assetSyncUpload == null || BBSSettings.assetSyncUpload.get());

        updateOversizedAndLocalSets(assetsFolder, serverSizes, maxBytes);

        List<String> toDownload = doDownload ? collectDownloads(assetsFolder, serverSha1, serverSizes, maxBytes) : Collections.emptyList();
        List<Path> toUpload = doUpload ? CollabAssetUploadClient.collectUploads(assetsFolder, serverSha1, maxBytes) : Collections.emptyList();

        pickNewerSide(assetsFolder.toPath(), toDownload, toUpload, serverMtimes);

        if (toDownload.isEmpty() && toUpload.isEmpty())
        {
            AssetSyncTracker.abortIfEmpty();
        }
        else
        {
            if (!toDownload.isEmpty())
            {
                for (String rel : toDownload)
                {
                    CollabAssetDownloadWriter.watch(rel);
                    AssetSyncTracker.pending(rel, AssetSyncTracker.Dir.DOWNLOAD);
                }

                requestChunksOnMain(client, toDownload);
            }

            if (!toUpload.isEmpty())
            {
                CollabAssetUploadClient.uploadFiles(client, assetsFolder.toPath(), toUpload);
            }
        }

        HASH_CACHE.saveIfDirty();
        CollabAssetUploadClient.scheduleAssetInventory();
    }

    private static void processHintDiff(MinecraftClient client, MapType hintPayload)
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || !assetsFolder.exists())
        {
            return;
        }

        long maxBytes = effectiveMaxAssetBytes();
        List<String> wanted = new ArrayList<>();

        for (String rel : hintPayload.keys())
        {
            if (!AssetPaths.isPublishable(rel))
            {
                continue;
            }

            MapType entry = hintPayload.getMap(rel);
            String sha1 = entry.getString("sha1");
            long size = entry.getLong("size");
            long mtime = entry.getLong("mtime");

            synchronized (MANIFEST_LOCK)
            {
                LAST_SERVER_SHA1.put(rel, sha1);
                LAST_SERVER_SIZE.put(rel, size);
                LAST_SERVER_MTIME.put(rel, mtime);
            }

            if (maxBytes > 0L && size > maxBytes)
            {
                OversizedAssets.mark(rel, size);

                String modelId = ModelPathUtils.extractModelId(rel);

                if (modelId != null)
                {
                    TOO_LARGE_MODELS.add(modelId);
                }

                createPlaceholderStub(assetsFolder, rel);

                continue;
            }

            OversizedAssets.unmark(rel);

            try
            {
                Path dest = AssetPaths.resolveSafe(assetsFolder, rel);

                if (dest != null && Files.isRegularFile(dest) && (sha1.equalsIgnoreCase(HASH_CACHE.getSha1(dest)) || isLocalNewer(dest, rel, mtime)))
                {
                    continue;
                }
            }
            catch (Exception ignored)
            {}

            CollabAssetDownloadWriter.watch(rel);
            AssetSyncTracker.pending(rel, AssetSyncTracker.Dir.PUSH);
            wanted.add(rel);
        }

        if (!wanted.isEmpty())
        {
            requestChunksOnMain(client, wanted);
        }
    }

    private static void updateOversizedAndLocalSets(File assetsFolder, Map<String, Long> serverSizes, long maxBytes)
    {
        TOO_LARGE_MODELS.clear();
        OversizedAssets.clear();

        Map<String, Long> modelTotals = new HashMap<>();

        for (Map.Entry<String, Long> entry : serverSizes.entrySet())
        {
            long size = entry.getValue();

            if (maxBytes > 0L && size > maxBytes)
            {
                OversizedAssets.mark(entry.getKey(), size);
                createPlaceholderStub(assetsFolder, entry.getKey());
            }

            String modelId = ModelPathUtils.extractModelId(entry.getKey());

            if (modelId != null)
            {
                modelTotals.merge(modelId, size, Long::sum);
            }
        }

        if (maxBytes > 0L)
        {
            for (Map.Entry<String, Long> total : modelTotals.entrySet())
            {
                if (total.getValue() > maxBytes)
                {
                    TOO_LARGE_MODELS.add(total.getKey());
                }
            }
        }

        LOCAL_ONLY_MODELS.clear();

        File modelsDir = new File(assetsFolder, "models");
        File[] children = modelsDir.listFiles();

        if (children != null)
        {
            for (File child : children)
            {
                String name = child.getName();

                if (child.isDirectory() && !modelTotals.containsKey(name))
                {
                    LOCAL_ONLY_MODELS.add(name);
                }
            }
        }
    }

    private static List<String> collectDownloads(File assetsFolder, Map<String, String> serverSha1, Map<String, Long> serverSizes, long maxBytes)
    {
        List<String> missing = new ArrayList<>();

        for (Map.Entry<String, String> entry : serverSha1.entrySet())
        {
            String rel = entry.getKey();

            if (maxBytes > 0L && serverSizes.getOrDefault(rel, 0L) > maxBytes)
            {
                continue;
            }

            Path local = AssetPaths.resolveSafe(assetsFolder, rel);

            if (local == null)
            {
                continue;
            }

            try
            {
                if (Files.isRegularFile(local) && entry.getValue().equalsIgnoreCase(HASH_CACHE.getSha1(local)))
                {
                    continue;
                }
            }
            catch (Exception ignored)
            {}

            missing.add(rel);
        }

        return missing;
    }

    /**
     * A file that differs on both sides is in both lists, and doing both would swap the two versions or put the old one
     * over the new one: only the newer side is kept.
     */
    private static void pickNewerSide(Path root, List<String> toDownload, List<Path> toUpload, Map<String, Long> serverMtimes)
    {
        Set<String> downloads = new HashSet<>(toDownload);
        Set<String> kept = new HashSet<>();

        toUpload.removeIf((path) ->
        {
            String rel = root.relativize(path).toString().replace(File.separator, "/");

            if (!downloads.contains(rel))
            {
                return false;
            }

            if (isLocalNewer(path, rel, serverMtimes.getOrDefault(rel, 0L)))
            {
                kept.add(rel);

                return false;
            }

            return true;
        });
        toDownload.removeAll(kept);
    }

    /** Whether the file here is a newer version that this player can send, instead of one to replace with the server's. */
    private static boolean isLocalNewer(Path local, String rel, long serverMtime)
    {
        if (BBSSettings.assetSyncUpload != null && !BBSSettings.assetSyncUpload.get())
        {
            return false;
        }

        if (!BbsOpClientState.canEdit(BbsOpDomain.UPLOAD) || !BbsOpClientState.canEdit(CollabAssetUploadServer.requiredUploadDomain(rel)))
        {
            return false;
        }

        try
        {
            return Files.getLastModifiedTime(local).toMillis() > serverMtime;
        }
        catch (IOException e)
        {
            return false;
        }
    }

    private static void createPlaceholderStub(File assetsFolder, String relPath)
    {
        try
        {
            Path dest = AssetPaths.resolveSafe(assetsFolder, relPath);

            if (dest == null || Files.exists(dest))
            {
                return;
            }

            Files.createDirectories(dest.getParent());

            String name = dest.getFileName().toString().toLowerCase(Locale.ROOT);
            byte[] content = name.endsWith(".json")
                ? new byte[]{'{', '}'}
                : (name.endsWith(".png") ? PLACEHOLDER_PNG : new byte[0]);

            SelfWriteGuard.record(dest);
            Files.write(dest, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        }
        catch (Exception ignored)
        {}
    }

    private static long effectiveMaxAssetBytes()
    {
        int localMb = BBSSettings.assetSyncMaxMb == null ? 256 : Math.max(0, BBSSettings.assetSyncMaxMb.get());
        int remoteMb = serverAssetMaxMb;
        int mb = localMb <= 0 ? Math.max(0, remoteMb) : (remoteMb <= 0 ? localMb : Math.min(localMb, remoteMb));

        return mb <= 0 ? 0L : mb * 1024L * 1024L;
    }

    private static long getAutoSyncCooldownMs()
    {
        int sec = BBSSettings.assetAutoSyncCooldownSec == null ? 20 : Math.max(5, BBSSettings.assetAutoSyncCooldownSec.get());

        return sec * 1000L;
    }
}

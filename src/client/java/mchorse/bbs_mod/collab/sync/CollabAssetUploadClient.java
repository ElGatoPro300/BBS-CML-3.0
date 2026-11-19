package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.network.CollabAssetClientNetwork;
import mchorse.bbs_mod.collab.utils.AssetPaths;
import mchorse.bbs_mod.collab.utils.TokenBucket;
import mchorse.bbs_mod.data.types.MapType;

import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Client-side sliced uploader (byte-rate limited via {@link TokenBucket}) and delta inventory reporter.
 */
final class CollabAssetUploadClient
{
    private static final TokenBucket UPLOAD_BUCKET = new TokenBucket(0L);
    private static final Map<String, String> LAST_REPORTED_SHA1 = new HashMap<>();
    private static final AtomicBoolean INVENTORY_IN_FLIGHT = new AtomicBoolean(false);
    private static final AtomicBoolean INVENTORY_DIRTY = new AtomicBoolean(false);

    private static volatile int cachedUploadKbps = -1;

    private CollabAssetUploadClient()
    {}

    static void reset()
    {
        cachedUploadKbps = -1;
        UPLOAD_BUCKET.reset();
        INVENTORY_DIRTY.set(false);

        synchronized (LAST_REPORTED_SHA1)
        {
            LAST_REPORTED_SHA1.clear();
        }
    }

    static List<Path> collectUploads(File assetsFolder, Map<String, String> serverSha1, long maxBytes)
    {
        List<Path> uploads = new ArrayList<>();
        Path root = assetsFolder.toPath();

        try (Stream<Path> walk = Files.walk(root))
        {
            walk.filter(Files::isRegularFile).forEach((p) ->
            {
                String rel = root.relativize(p).toString().replace(File.separator, "/");

                if (!AssetPaths.isPublishable(rel) || OversizedAssets.sizeOf(rel) != null)
                {
                    return;
                }

                try
                {
                    if (maxBytes > 0L && Files.size(p) > maxBytes)
                    {
                        return;
                    }

                    String expected = serverSha1.get(rel);
                    String localSha1 = CollabAssetSyncClient.HASH_CACHE.getSha1(p);

                    if (expected == null || !expected.equalsIgnoreCase(localSha1))
                    {
                        uploads.add(p);
                    }
                }
                catch (Exception ignored)
                {}
            });
        }
        catch (Exception ignored)
        {}

        return uploads;
    }

    static void uploadFiles(MinecraftClient client, Path assetsRoot, List<Path> files)
    {
        long batchBytes = getUploadBatchBytes();
        long intervalMs = getUploadIntervalMs();

        for (Path path : files)
        {
            if (!CollabAssetSyncClient.isConnected())
            {
                return;
            }

            String rel = assetsRoot.relativize(path).toString().replace(File.separator, "/");

            AssetSyncTracker.pending(rel, AssetSyncTracker.Dir.UPLOAD);

            try
            {
                uploadSingleFile(client, path, rel, batchBytes, intervalMs);
                AssetSyncTracker.done(rel);
            }
            catch (Exception e)
            {
                AssetSyncTracker.error(rel);
            }
        }
    }

    static void scheduleAssetInventory()
    {
        if (!CollabAssetSyncClient.isConnected())
        {
            return;
        }

        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || !assetsFolder.exists())
        {
            return;
        }

        if (!INVENTORY_IN_FLIGHT.compareAndSet(false, true))
        {
            INVENTORY_DIRTY.set(true);

            return;
        }

        Thread thread = new Thread(() ->
        {
            try
            {
                do
                {
                    INVENTORY_DIRTY.set(false);
                    sendInventoryDeltaNow(assetsFolder);
                }
                while (INVENTORY_DIRTY.get());
            }
            finally
            {
                INVENTORY_IN_FLIGHT.set(false);
            }
        }, "BBSCollab-AssetInventory");

        thread.setDaemon(true);
        thread.start();
    }

    private static void uploadSingleFile(MinecraftClient client, Path path, String relPath, long batchBytes, long intervalMs) throws Exception
    {
        long size = Files.size(path);
        int totalSlices = (int) Math.max(1L, (size + batchBytes - 1L) / batchBytes);
        String sha1 = CollabAssetSyncClient.HASH_CACHE.getSha1(path);
        long mtime = Files.getLastModifiedTime(path).toMillis();
        long baseMtime = CollabAssetSyncClient.getLastServerMtime(relPath);

        try (FileChannel ch = FileChannel.open(path, StandardOpenOption.READ))
        {
            for (int seq = 0; seq < totalSlices; seq++)
            {
                long offset = seq * batchBytes;
                int len = (int) Math.min(batchBytes, size - offset);
                ByteBuffer bb = ByteBuffer.allocate(len);

                while (bb.hasRemaining())
                {
                    int r = ch.read(bb, offset + bb.position());

                    if (r < 0)
                    {
                        break;
                    }
                }

                byte[] slice = bb.array();

                AssetSyncTracker.active(relPath, AssetSyncTracker.Dir.UPLOAD);

                long waitNs = reserveUploadBudget(slice.length);

                if (waitNs > 0L)
                {
                    Thread.sleep(waitNs / 1_000_000L, (int) (waitNs % 1_000_000L));
                }

                int fSeq = seq;

                client.execute(() -> CollabAssetClientNetwork.sendAssetUploadSlice(relPath, fSeq, totalSlices, size, sha1, mtime, baseMtime, slice));

                if (seq < totalSlices - 1 && intervalMs > 0L && cachedUploadKbps <= 0)
                {
                    Thread.sleep(Math.min(intervalMs, 50L));
                }
            }
        }
    }

    private static void sendInventoryDeltaNow(File assetsFolder)
    {
        Path root = assetsFolder.toPath();
        Map<String, String> local = new HashMap<>();

        try (Stream<Path> walk = Files.walk(root))
        {
            walk.filter(Files::isRegularFile).forEach((p) ->
            {
                try
                {
                    String rel = root.relativize(p).toString().replace(File.separator, "/");

                    if (AssetPaths.isPublishable(rel))
                    {
                        local.put(rel, CollabAssetSyncClient.HASH_CACHE.getSha1(p));
                    }
                }
                catch (Exception ignored)
                {}
            });
        }
        catch (Exception ignored)
        {
            return;
        }

        MapType changed = new MapType();
        int changes = 0;

        synchronized (LAST_REPORTED_SHA1)
        {
            for (Map.Entry<String, String> e : local.entrySet())
            {
                String prev = LAST_REPORTED_SHA1.get(e.getKey());

                if (prev == null || !prev.equalsIgnoreCase(e.getValue()))
                {
                    changed.putString(e.getKey(), e.getValue());
                    changes += 1;
                }
            }

            for (String old : LAST_REPORTED_SHA1.keySet())
            {
                if (!local.containsKey(old))
                {
                    changed.putString(old, "");
                    changes += 1;
                }
            }

            if (changes == 0)
            {
                return;
            }

            LAST_REPORTED_SHA1.clear();
            LAST_REPORTED_SHA1.putAll(local);
        }

        CollabAssetSyncClient.HASH_CACHE.saveIfDirty();
        MinecraftClient.getInstance().execute(() -> CollabAssetClientNetwork.sendAssetReport(changed, true));
    }

    private static long reserveUploadBudget(int bytes)
    {
        int kbps = BBSSettings.assetUploadKbps == null ? 0 : Math.max(0, BBSSettings.assetUploadKbps.get());

        if (kbps != cachedUploadKbps)
        {
            cachedUploadKbps = kbps;
            UPLOAD_BUCKET.setRate(kbps * 1024L);
        }

        return UPLOAD_BUCKET.reserve(bytes);
    }

    private static long getUploadBatchBytes()
    {
        int kb = BBSSettings.assetUploadBatchKb == null ? 4096 : Math.max(30, BBSSettings.assetUploadBatchKb.get());

        return kb * 1024L;
    }

    private static long getUploadIntervalMs()
    {
        return BBSSettings.assetUploadIntervalMs == null ? 10L : Math.max(0L, BBSSettings.assetUploadIntervalMs.get());
    }
}

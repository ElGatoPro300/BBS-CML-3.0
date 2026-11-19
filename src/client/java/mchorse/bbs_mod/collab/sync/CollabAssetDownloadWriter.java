package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.collab.utils.AssetPaths;

import net.minecraft.client.MinecraftClient;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Bounded single-writer disk sink and stall-recovery watchdog for downloaded asset slices.
 */
final class CollabAssetDownloadWriter
{
    private static final int WRITER_QUEUE_CAP = 32;
    private static final long DOWNLOAD_STALL_MS = 20_000L;
    private static final long DOWNLOAD_QUEUE_GRACE_MS = 180_000L;
    private static final int DOWNLOAD_STALL_RETRIES = 3;

    private static final ConcurrentHashMap<String, FileChannel> OPEN_SINKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, long[]> PENDING_DOWNLOADS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> DOWNLOAD_RETRIES = new ConcurrentHashMap<>();

    private static final ExecutorService ASSET_WRITER = new ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(WRITER_QUEUE_CAP),
        (r) ->
        {
            Thread t = new Thread(r, "BBSCollab-ClientAssetWrite");

            t.setDaemon(true);

            return t;
        },
        new ThreadPoolExecutor.CallerRunsPolicy()
        {
            @Override
            public void rejectedExecution(Runnable r, ThreadPoolExecutor executor)
            {
                try
                {
                    executor.getQueue().put(r);
                }
                catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                }
            }
        }
    );

    private static final ScheduledExecutorService WATCHDOG = Executors.newSingleThreadScheduledExecutor((r) ->
    {
        Thread t = new Thread(r, "BBSCollab-DownloadWatchdog");

        t.setDaemon(true);

        return t;
    });

    private static volatile boolean watchdogStarted;

    private CollabAssetDownloadWriter()
    {}

    static void enqueueSlice(MinecraftClient client, String relPath, boolean isPush, int seq, int totalSlices, long totalSize, String expectedSha1, long serverMtime, byte[] slice)
    {
        touch(relPath);
        AssetSyncTracker.active(relPath, isPush ? AssetSyncTracker.Dir.PUSH : AssetSyncTracker.Dir.DOWNLOAD);
        ASSET_WRITER.execute(() -> writeSlice(client, relPath, isPush, seq, totalSlices, totalSize, expectedSha1, serverMtime, slice));
    }

    static void watch(String relPath)
    {
        synchronized (CollabAssetDownloadWriter.class)
        {
            if (!watchdogStarted)
            {
                watchdogStarted = true;
                WATCHDOG.scheduleWithFixedDelay(CollabAssetDownloadWriter::checkStalls, 10L, 5L, TimeUnit.SECONDS);
            }
        }

        PENDING_DOWNLOADS.computeIfAbsent(relPath, (k) -> new long[]{System.currentTimeMillis(), 0L, 0L});
    }

    static void purgeStaleTemps()
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null || !assetsFolder.exists())
        {
            return;
        }

        Thread thread = new Thread(() ->
        {
            try (Stream<Path> walk = Files.walk(assetsFolder.toPath()))
            {
                walk.filter(Files::isRegularFile)
                    .filter((p) -> AssetPaths.isTransferTemp(p.getFileName().toString()))
                    .forEach((p) ->
                    {
                        try
                        {
                            Files.deleteIfExists(p);
                        }
                        catch (IOException ignored)
                        {}
                    });
            }
            catch (Exception ignored)
            {}
        }, "BBSCollab-TempCleanup");

        thread.setDaemon(true);
        thread.start();
    }

    static void reset()
    {
        PENDING_DOWNLOADS.clear();
        DOWNLOAD_RETRIES.clear();
        closeAllSinks();
    }

    private static void writeSlice(MinecraftClient client, String relPath, boolean isPush, int seq, int totalSlices, long totalSize, String expectedSha1, long serverMtime, byte[] slice)
    {
        File assetsFolder = BBSMod.getAssetsFolder();

        if (assetsFolder == null)
        {
            return;
        }

        Path dest = AssetPaths.resolveSafe(assetsFolder, relPath);
        Path part = AssetPaths.resolveSafe(assetsFolder, relPath + AssetPaths.DOWNLOAD_TEMP_SUFFIX);

        if (dest == null || part == null)
        {
            PENDING_DOWNLOADS.remove(relPath);
            AssetSyncTracker.error(relPath);

            return;
        }

        try
        {
            if (seq == 0)
            {
                closeSink(part);
                Files.createDirectories(part.getParent());

                FileChannel ch = FileChannel.open(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);

                OPEN_SINKS.put(part.toString(), ch);
            }

            FileChannel ch = OPEN_SINKS.get(part.toString());

            if (ch == null)
            {
                return;
            }

            ByteBuffer bb = ByteBuffer.wrap(slice);

            while (bb.hasRemaining())
            {
                ch.write(bb);
            }

            if (seq < totalSlices - 1)
            {
                return;
            }

            closeSink(part);
            commitDownload(client, part, dest, relPath, isPush, totalSize, expectedSha1, serverMtime);
        }
        catch (Exception e)
        {
            closeSink(part);

            try
            {
                Files.deleteIfExists(part);
            }
            catch (IOException ignored)
            {}

            if (!isPush && DOWNLOAD_RETRIES.merge(relPath, 1, Integer::sum) <= 2)
            {
                CollabAssetSyncClient.requestChunksOnMain(client, Collections.singletonList(relPath));

                return;
            }

            PENDING_DOWNLOADS.remove(relPath);
            AssetSyncTracker.error(relPath);
        }
    }

    private static void commitDownload(MinecraftClient client, Path part, Path dest, String relPath, boolean isPush, long totalSize, String expectedSha1, long serverMtime) throws IOException
    {
        if (Files.size(part) != totalSize)
        {
            throw new IOException("Downloaded size mismatch for " + relPath);
        }

        String actualSha1 = AssetHashCache.sha1OfFile(part);

        if (expectedSha1 != null && !expectedSha1.isEmpty() && !expectedSha1.equalsIgnoreCase(actualSha1))
        {
            throw new IOException("Downloaded SHA-1 mismatch for " + relPath);
        }

        Files.createDirectories(dest.getParent());
        SelfWriteGuard.record(dest);

        try
        {
            Files.move(part, dest, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (Exception e)
        {
            Files.move(part, dest, StandardCopyOption.REPLACE_EXISTING);
        }

        if (serverMtime > 0L)
        {
            try
            {
                Files.setLastModifiedTime(dest, FileTime.fromMillis(serverMtime));
            }
            catch (IOException ignored)
            {}
        }

        CollabAssetSyncClient.HASH_CACHE.putKnown(dest, actualSha1);
        PENDING_DOWNLOADS.remove(relPath);
        DOWNLOAD_RETRIES.remove(relPath);
        AssetSyncTracker.done(relPath);
        CollabAssetSyncClient.scheduleAssetReload(client);

        if (isPush)
        {
            CollabAssetUploadClient.scheduleAssetInventory();
        }
    }

    private static void touch(String relPath)
    {
        long[] state = PENDING_DOWNLOADS.get(relPath);

        if (state != null)
        {
            state[1] = System.currentTimeMillis();
        }
    }

    private static void checkStalls()
    {
        if (PENDING_DOWNLOADS.isEmpty() || !CollabAssetSyncClient.isConnected())
        {
            return;
        }

        long now = System.currentTimeMillis();
        List<String> retry = new ArrayList<>();

        for (String rel : new ArrayList<>(PENDING_DOWNLOADS.keySet()))
        {
            long[] state = PENDING_DOWNLOADS.get(rel);

            if (state == null)
            {
                continue;
            }

            boolean started = state[1] > 0L;
            long elapsed = started ? now - state[1] : now - state[0];
            long limit = started ? DOWNLOAD_STALL_MS : DOWNLOAD_QUEUE_GRACE_MS;

            if (elapsed < limit)
            {
                continue;
            }

            if (state[2] >= DOWNLOAD_STALL_RETRIES)
            {
                PENDING_DOWNLOADS.remove(rel);
                AssetSyncTracker.error(rel);

                continue;
            }

            state[2] += 1L;
            state[1] = now;
            retry.add(rel);
        }

        if (!retry.isEmpty())
        {
            CollabAssetSyncClient.requestChunksOnMain(MinecraftClient.getInstance(), retry);
        }
    }

    private static void closeSink(Path part)
    {
        FileChannel ch = OPEN_SINKS.remove(part.toString());

        if (ch != null)
        {
            try
            {
                ch.close();
            }
            catch (IOException ignored)
            {}
        }
    }

    private static void closeAllSinks()
    {
        for (String key : new ArrayList<>(OPEN_SINKS.keySet()))
        {
            FileChannel ch = OPEN_SINKS.remove(key);

            if (ch != null)
            {
                try
                {
                    ch.close();
                }
                catch (IOException ignored)
                {}
            }
        }
    }
}

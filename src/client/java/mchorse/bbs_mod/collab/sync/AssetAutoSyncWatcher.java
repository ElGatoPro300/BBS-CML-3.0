package mchorse.bbs_mod.collab.sync;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.collab.utils.AssetPaths;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.TimeUnit;

/**
 * Watches {@code config/bbs/assets} for local edits and triggers debounced collab sync passes.
 */
public final class AssetAutoSyncWatcher
{
    private static final long QUIET_MS = 1200L;

    private static volatile boolean started;
    private static volatile long pendingSince;

    private AssetAutoSyncWatcher()
    {}

    public static synchronized void ensureStarted()
    {
        if (started)
        {
            return;
        }

        started = true;

        Thread thread = new Thread(AssetAutoSyncWatcher::runLoop, "BBSCollab-AssetWatcher");

        thread.setDaemon(true);
        thread.start();
    }

    public static void clearPending()
    {
        pendingSince = 0L;
    }

    private static void runLoop()
    {
        File folder = BBSMod.getAssetsFolder();

        if (folder == null || (!folder.exists() && !folder.mkdirs()))
        {
            started = false;

            return;
        }

        try (WatchService watcher = FileSystems.getDefault().newWatchService())
        {
            registerAll(folder.toPath(), watcher);

            while (true)
            {
                long waitMs = pendingSince > 0L ? 400L : 5000L;
                WatchKey key = watcher.poll(waitMs, TimeUnit.MILLISECONDS);

                if (key != null)
                {
                    if (drainEvents(key, watcher))
                    {
                        pendingSince = System.currentTimeMillis();
                    }

                    key.reset();
                }

                if (pendingSince > 0L && System.currentTimeMillis() - pendingSince >= QUIET_MS)
                {
                    pendingSince = 0L;

                    if (isAutoSyncEnabled() && CollabAssetSyncClient.isConnected())
                    {
                        CollabAssetSyncClient.autoSync();
                    }
                }
            }
        }
        catch (InterruptedException e)
        {
            Thread.currentThread().interrupt();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
        finally
        {
            started = false;
        }
    }

    private static boolean drainEvents(WatchKey key, WatchService watcher)
    {
        Path dir = (Path) key.watchable();
        boolean relevant = false;

        for (WatchEvent<?> event : key.pollEvents())
        {
            WatchEvent.Kind<?> kind = event.kind();

            if (kind == StandardWatchEventKinds.OVERFLOW)
            {
                relevant = true;

                continue;
            }

            Object ctx = event.context();

            if (!(ctx instanceof Path))
            {
                continue;
            }

            Path child = dir.resolve((Path) ctx);
            String name = child.getFileName() == null ? "" : child.getFileName().toString();

            if (AssetPaths.isTransferTemp(name) || SelfWriteGuard.isSelfWrite(child))
            {
                continue;
            }

            relevant = true;

            if (kind == StandardWatchEventKinds.ENTRY_CREATE && Files.isDirectory(child))
            {
                registerAll(child, watcher);
            }
        }

        return relevant;
    }

    private static void registerAll(Path root, WatchService watcher)
    {
        try
        {
            Files.walkFileTree(root, new SimpleFileVisitor<>()
            {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException
                {
                    try
                    {
                        dir.register(watcher, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY, StandardWatchEventKinds.ENTRY_DELETE);
                    }
                    catch (IOException ignored)
                    {}

                    return FileVisitResult.CONTINUE;
                }
            });
        }
        catch (Exception ignored)
        {}
    }

    private static boolean isAutoSyncEnabled()
    {
        return BBSSettings.assetAutoSync == null || BBSSettings.assetAutoSync.get();
    }
}

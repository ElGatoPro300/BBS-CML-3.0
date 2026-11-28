package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;

import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Gradual single-worker downloader for About and News banners.
 *
 * <p>Drains requested images one at a time on a low-priority daemon thread with
 * cooperative pacing, exposing an immutable status snapshot so the UI can show
 * what is currently downloading or uploading to the GPU.</p>
 */
public final class GradualImageDownloader
{
    private static final long RETRY_COOLDOWN_MS = 300_000L;
    private static final long NETWORK_PACING_MS = 45L;

    public enum Phase
    {
        IDLE,
        DOWNLOADING,
        LOADING_TEXTURES
    }

    public record Status(
        Phase phase,
        int completed,
        int total,
        int gpuPending,
        String currentLabel
    )
    {
        public boolean isActive()
        {
            return this.phase != Phase.IDLE;
        }

        public float progress()
        {
            if (this.total <= 0)
            {
                return -1F;
            }

            return Math.min(1F, Math.max(0F, (float) this.completed / (float) this.total));
        }
    }

    private record Request(String key, String url, String label, String folder, Path targetDir)
    {}

    private final NewsSource source;
    private final Logger logger;

    private final Object lock = new Object();
    private final Map<String, Link> images = new ConcurrentHashMap<>();
    private final Map<String, Long> attemptedUntil = new ConcurrentHashMap<>();
    private final Deque<Request> queue = new ArrayDeque<>();
    private final Set<String> queuedKeys = new HashSet<>();

    private String activeKey;
    private String activeLabel = "";
    private boolean workerRunning;
    private int batchCompleted;
    private int batchTotal;

    GradualImageDownloader(NewsSource source, Logger logger)
    {
        this.source = source;
        this.logger = logger;
    }

    public Link request(String url, String label, String folder, Path targetDir)
    {
        if (url == null || url.isBlank())
        {
            return null;
        }

        String key = keyFor(folder, url);
        Link cached = this.images.get(key);

        if (cached != null)
        {
            return cached;
        }

        long now = System.currentTimeMillis();

        if (now < this.attemptedUntil.getOrDefault(key, 0L))
        {
            return null;
        }

        String displayLabel = sanitizeLabel(url, label);

        synchronized (this.lock)
        {
            if (key.equals(this.activeKey) || !this.queuedKeys.add(key))
            {
                return null;
            }

            if (!this.workerRunning && this.queue.isEmpty())
            {
                this.batchCompleted = 0;
                this.batchTotal = 0;
            }

            this.attemptedUntil.put(key, now + RETRY_COOLDOWN_MS);
            this.queue.addLast(new Request(key, url, displayLabel, folder, targetDir));
            this.batchTotal++;

            if (!this.workerRunning)
            {
                this.workerRunning = true;
                this.startWorker();
            }
        }

        return null;
    }

    public boolean isDownloading(String url, String folder)
    {
        if (url == null || url.isBlank())
        {
            return false;
        }

        String key = keyFor(folder, url);

        synchronized (this.lock)
        {
            return key.equals(this.activeKey) || this.queuedKeys.contains(key);
        }
    }

    public void resetRetries()
    {
        this.attemptedUntil.clear();
    }

    public Status getStatus()
    {
        int gpuPending = BBSModClient.getTextures().getAsyncLoadingCount();

        synchronized (this.lock)
        {
            if (this.workerRunning || !this.queue.isEmpty())
            {
                return new Status(
                    Phase.DOWNLOADING,
                    this.batchCompleted,
                    this.batchTotal,
                    gpuPending,
                    this.activeLabel
                );
            }
        }

        if (gpuPending > 0)
        {
            return new Status(Phase.LOADING_TEXTURES, 0, gpuPending, gpuPending, "");
        }

        return new Status(Phase.IDLE, 0, 0, 0, "");
    }

    private void startWorker()
    {
        Thread thread = new Thread(this::runLoop, "BBS-Banner-Downloader");

        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        thread.start();
    }

    private void runLoop()
    {
        while (true)
        {
            Request next;

            synchronized (this.lock)
            {
                next = this.queue.pollFirst();

                if (next == null)
                {
                    this.activeKey = null;
                    this.activeLabel = "";
                    this.workerRunning = false;

                    return;
                }

                this.queuedKeys.remove(next.key());
                this.activeKey = next.key();
                this.activeLabel = next.label();
            }

            boolean downloadedFromNetwork = false;

            try
            {
                NewsSource.ImageFetch result = this.source.fetchImage(next.url(), next.targetDir());
                downloadedFromNetwork = result.downloaded();
                Link link = Link.assets(next.folder() + "/" + result.file().getFileName());

                this.images.put(next.key(), link);
            }
            catch (Exception exception)
            {
                this.logger.debug("Unable to load news image {}", next.url(), exception);
            }
            finally
            {
                synchronized (this.lock)
                {
                    this.batchCompleted++;
                    this.activeKey = null;
                }
            }

            Thread.yield();

            if (downloadedFromNetwork)
            {
                try
                {
                    Thread.sleep(NETWORK_PACING_MS);
                }
                catch (InterruptedException interrupted)
                {
                    Thread.currentThread().interrupt();

                    synchronized (this.lock)
                    {
                        this.activeKey = null;
                        this.activeLabel = "";
                        this.workerRunning = false;
                    }

                    return;
                }
            }
        }
    }

    private static String keyFor(String folder, String url)
    {
        return folder + "|" + url;
    }

    private static String sanitizeLabel(String url, String label)
    {
        if (label != null && !label.isBlank())
        {
            return label.trim();
        }

        int slash = url.lastIndexOf('/');

        return slash >= 0 && slash + 1 < url.length() ? url.substring(slash + 1) : url;
    }
}

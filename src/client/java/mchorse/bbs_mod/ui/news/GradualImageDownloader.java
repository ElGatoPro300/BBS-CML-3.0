package mchorse.bbs_mod.ui.news;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.resources.Link;

import org.slf4j.Logger;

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

    private record Request(String url, String label)
    {}

    private final NewsSource source;
    private final String folder;
    private final Logger logger;

    private final Object lock = new Object();
    private final Map<String, Link> images = new ConcurrentHashMap<>();
    private final Map<String, Long> attemptedUntil = new ConcurrentHashMap<>();
    private final Deque<Request> queue = new ArrayDeque<>();
    private final Set<String> queuedUrls = new HashSet<>();

    private String activeUrl;
    private String activeLabel = "";
    private boolean workerRunning;
    private int batchCompleted;
    private int batchTotal;

    GradualImageDownloader(NewsSource source, String folder, Logger logger)
    {
        this.source = source;
        this.folder = folder;
        this.logger = logger;
    }

    public Link request(String url, String label)
    {
        if (url == null || url.isBlank())
        {
            return null;
        }

        Link cached = this.images.get(url);

        if (cached != null)
        {
            return cached;
        }

        long now = System.currentTimeMillis();

        if (now < this.attemptedUntil.getOrDefault(url, 0L))
        {
            return null;
        }

        String displayLabel = sanitizeLabel(url, label);

        synchronized (this.lock)
        {
            if (url.equals(this.activeUrl) || !this.queuedUrls.add(url))
            {
                return null;
            }

            if (!this.workerRunning && this.queue.isEmpty())
            {
                this.batchCompleted = 0;
                this.batchTotal = 0;
            }

            this.attemptedUntil.put(url, now + RETRY_COOLDOWN_MS);
            this.queue.addLast(new Request(url, displayLabel));
            this.batchTotal++;

            if (!this.workerRunning)
            {
                this.workerRunning = true;
                this.startWorker();
            }
        }

        return null;
    }

    public boolean isDownloading(String url)
    {
        if (url == null || url.isBlank())
        {
            return false;
        }

        synchronized (this.lock)
        {
            return url.equals(this.activeUrl) || this.queuedUrls.contains(url);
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
                    this.activeUrl = null;
                    this.activeLabel = "";
                    this.workerRunning = false;

                    return;
                }

                this.queuedUrls.remove(next.url());
                this.activeUrl = next.url();
                this.activeLabel = next.label();
            }

            boolean downloadedFromNetwork = false;

            try
            {
                NewsSource.ImageFetch result = this.source.fetchImage(next.url());
                downloadedFromNetwork = result.downloaded();
                Link link = Link.assets(this.folder + "/" + result.file().getFileName());

                this.images.put(next.url(), link);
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
                    this.activeUrl = null;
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
                        this.activeUrl = null;
                        this.activeLabel = "";
                        this.workerRunning = false;
                    }

                    return;
                }
            }
        }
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

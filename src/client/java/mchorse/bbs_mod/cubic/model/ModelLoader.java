package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.VideoRecorder;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Bounded multithreaded priority model loader: on-demand visible models jump ahead of
 * low-priority background preloads, background preloading pauses while recording video,
 * and idle worker threads exit automatically so no background threads leak.
 */
public class ModelLoader
{
    private static final long IDLE_TIMEOUT_MS = 5000L;
    private static final long RECORDING_PAUSE_MS = 250L;

    private final ModelManager manager;
    private final int maxWorkers;

    private final Deque<String> highPriority = new ArrayDeque<>();
    private final Deque<String> backgroundQueue = new ArrayDeque<>();
    private final Set<String> queuedHigh = new HashSet<>();
    private final Set<String> queuedLow = new HashSet<>();
    private final Set<String> inFlight = new HashSet<>();

    private int activeWorkers;
    private int nextThreadId;

    public ModelLoader(ModelManager manager)
    {
        this.manager = manager;

        int cores = Runtime.getRuntime().availableProcessors();

        this.maxWorkers = Math.max(2, Math.min(4, cores / 2));
    }

    public void add(String key)
    {
        this.requestHighPriority(key);
    }

    public synchronized void requestHighPriority(String key)
    {
        if (key == null || key.isEmpty() || this.inFlight.contains(key) || this.queuedHigh.contains(key))
        {
            return;
        }

        if (this.queuedLow.remove(key))
        {
            this.backgroundQueue.remove(key);
        }

        this.queuedHigh.add(key);
        this.highPriority.offer(key);
        this.ensureWorkers();
        this.notifyAll();
    }

    public synchronized void requestBackground(String key)
    {
        if (key == null || key.isEmpty()
            || this.inFlight.contains(key)
            || this.queuedHigh.contains(key)
            || this.queuedLow.contains(key))
        {
            return;
        }

        this.queuedLow.add(key);
        this.backgroundQueue.offer(key);
        this.ensureWorkers();
        this.notifyAll();
    }

    public synchronized void clearPending()
    {
        this.highPriority.clear();
        this.backgroundQueue.clear();
        this.queuedHigh.clear();
        this.queuedLow.clear();
        this.notifyAll();
    }

    private void ensureWorkers()
    {
        int pendingCount = this.highPriority.size() + this.backgroundQueue.size();
        int desired = Math.min(this.maxWorkers, Math.max(1, pendingCount));

        while (this.activeWorkers < desired)
        {
            this.activeWorkers += 1;
            this.nextThreadId += 1;

            Thread worker = new Thread(this::workerLoop, "BBS model loader-" + this.nextThreadId);

            worker.setDaemon(true);
            worker.setPriority(Math.max(Thread.MIN_PRIORITY, Thread.NORM_PRIORITY - 1));
            worker.start();
        }
    }

    private boolean isRecordingVideo()
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        return recorder != null && recorder.isRecording();
    }

    private void workerLoop()
    {
        try
        {
            while (true)
            {
                String model = this.pollNext();

                if (model == null)
                {
                    return;
                }

                try
                {
                    if (!this.manager.isLoadedOrFailed(model))
                    {
                        this.manager.loadModel(model);
                    }
                }
                catch (Exception e)
                {
                    e.printStackTrace();
                }
                finally
                {
                    synchronized (this)
                    {
                        this.inFlight.remove(model);
                    }
                }
            }
        }
        finally
        {
            synchronized (this)
            {
                this.activeWorkers -= 1;
            }
        }
    }

    private synchronized String pollNext()
    {
        long idleStart = -1L;

        while (true)
        {
            String next = this.highPriority.poll();

            if (next != null)
            {
                this.queuedHigh.remove(next);
                this.inFlight.add(next);

                return next;
            }

            if (!this.backgroundQueue.isEmpty())
            {
                if (this.isRecordingVideo())
                {
                    try
                    {
                        this.wait(RECORDING_PAUSE_MS);
                    }
                    catch (InterruptedException e)
                    {
                        Thread.currentThread().interrupt();

                        return null;
                    }

                    continue;
                }

                String bg = this.backgroundQueue.poll();

                if (bg != null)
                {
                    this.queuedLow.remove(bg);
                    this.inFlight.add(bg);

                    return bg;
                }
            }

            long now = System.currentTimeMillis();

            if (idleStart < 0L)
            {
                idleStart = now;
            }

            long remaining = IDLE_TIMEOUT_MS - (now - idleStart);

            if (remaining <= 0L)
            {
                return null;
            }

            try
            {
                this.wait(remaining);
            }
            catch (InterruptedException e)
            {
                Thread.currentThread().interrupt();

                return null;
            }
        }
    }
}

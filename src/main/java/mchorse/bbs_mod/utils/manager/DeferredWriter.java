package mchorse.bbs_mod.utils.manager;

import mchorse.bbs_mod.data.types.MapType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Writes saved documents on a worker thread, so the thread that asked for the save does not wait
 * for compression and disk.
 *
 * <p>It does not make a save any less safe: the write itself stays the atomic temporary-file swap
 * of {@code CompressedDataStorage}, so a crash while it runs leaves the previous file intact. What
 * a crash can cost is the newest save that had not been written yet, which is why
 * <ul>
 * <li>writes run in submission order on a single thread, and a newer save of a file replaces one
 *     still waiting for its turn instead of queueing behind it;</li>
 * <li>anything that reads or changes a file calls {@link #await} first, so it never sees a stale
 *     version or races a write in flight;</li>
 * <li>pending writes are flushed when the JVM exits, normally or through a crash report.</li>
 * </ul>
 */
public final class DeferredWriter
{
    private static final Logger LOGGER = LoggerFactory.getLogger(DeferredWriter.class);
    private static final long FLUSH_TIMEOUT_SECONDS = 30L;
    private static final DeferredWriter INSTANCE = new DeferredWriter();

    /** One file's write; {@code file} and {@code data} are what the save asked for. */
    @FunctionalInterface
    public interface Writer
    {
        void write(File file, MapType data) throws Exception;
    }

    private final Object lock = new Object();
    private final Map<Path, Job> jobs = new HashMap<>();
    private final ExecutorService executor;
    private volatile Thread thread;

    private DeferredWriter()
    {
        this.executor = Executors.newSingleThreadExecutor((runnable) ->
        {
            Thread created = new Thread(runnable, "BBS file writer");

            created.setDaemon(true);
            this.thread = created;

            return created;
        });

        Runtime.getRuntime().addShutdownHook(new Thread(this::flushAndStop, "BBS file writer flush"));
    }

    public static DeferredWriter get()
    {
        return INSTANCE;
    }

    /**
     * Queues {@code data} to be written to {@code file}. If a write of the same file is still
     * waiting, it is replaced by this one (only the newest version matters).
     *
     * @return whether the file was written, once it is known: the writer that threw did not. It is completed on the thread of the writer
     */
    public CompletableFuture<Boolean> submit(File file, MapType data, Writer writer)
    {
        Path key = key(file);
        Job job;

        synchronized (this.lock)
        {
            Job waiting = this.jobs.get(key);

            if (waiting != null && !waiting.started)
            {
                waiting.data = data;

                return waiting.done.copy();
            }

            job = new Job(data, writer);
            this.jobs.put(key, job);
        }

        try
        {
            this.executor.execute(() -> this.run(key, file, job));
        }
        catch (RejectedExecutionException exception)
        {
            /* The JVM is going down and the worker is gone: write here rather than lose it */
            this.run(key, file, job);
        }

        return job.done.copy();
    }

    /** Blocks until the newest queued write of {@code file}, if any, has finished. */
    public void await(File file)
    {
        Job job;

        synchronized (this.lock)
        {
            job = this.jobs.get(key(file));
        }

        this.waitFor(job);
    }

    /** Blocks until every write queued so far has finished. */
    public void awaitAll()
    {
        List<Job> pending;

        synchronized (this.lock)
        {
            pending = new ArrayList<>(this.jobs.values());
        }

        for (Job job : pending)
        {
            this.waitFor(job);
        }
    }

    private void waitFor(Job job)
    {
        /* The worker itself must never wait on its own queue */
        if (job == null || Thread.currentThread() == this.thread)
        {
            return;
        }

        try
        {
            job.done.get();
        }
        catch (InterruptedException exception)
        {
            Thread.currentThread().interrupt();
        }
        catch (ExecutionException exception)
        {
            /* Failures are reported by the write itself; the wait only needs it to be over */
        }
    }

    private void run(Path key, File file, Job job)
    {
        MapType data;
        boolean written = false;

        synchronized (this.lock)
        {
            job.started = true;
            data = job.data;
        }

        try
        {
            job.writer.write(file, data);
            written = true;
        }
        catch (Exception exception)
        {
            LOGGER.error("Unable to save {}", file, exception);
        }
        finally
        {
            synchronized (this.lock)
            {
                if (this.jobs.get(key) == job)
                {
                    this.jobs.remove(key);
                }
            }

            job.done.complete(written);
        }
    }

    private void flushAndStop()
    {
        this.executor.shutdown();

        try
        {
            if (!this.executor.awaitTermination(FLUSH_TIMEOUT_SECONDS, TimeUnit.SECONDS))
            {
                LOGGER.error("Pending saves did not finish within {} seconds", FLUSH_TIMEOUT_SECONDS);
            }
        }
        catch (InterruptedException exception)
        {
            Thread.currentThread().interrupt();
        }
    }

    private static Path key(File file)
    {
        return file.getAbsoluteFile().toPath().normalize();
    }

    private static final class Job
    {
        private final Writer writer;
        private final CompletableFuture<Boolean> done = new CompletableFuture<>();
        private MapType data;
        private boolean started;

        private Job(MapType data, Writer writer)
        {
            this.data = data;
            this.writer = writer;
        }
    }
}

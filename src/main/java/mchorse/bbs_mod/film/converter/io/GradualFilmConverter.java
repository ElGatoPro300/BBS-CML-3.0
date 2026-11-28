package mchorse.bbs_mod.film.converter.io;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Low-priority background worker that scans and converts CML 2.0 films gradually
 * across all worlds so the client stays responsive without lag spikes.
 */
public final class GradualFilmConverter
{
    private static final long PACING_DELAY_MS = 35L;

    public enum State
    {
        IDLE,
        SCANNING,
        READY,
        RUNNING,
        COMPLETED,
        CANCELLED,
        FAILED
    }

    public record Snapshot(
        State state,
        WorldFilmScanner.ScanResult scan,
        int processed,
        int total,
        int converted,
        int skipped,
        int failed,
        int warnings,
        String currentScope,
        String currentFilm,
        String error
    )
    {
        public float progress()
        {
            if (this.total <= 0)
            {
                return this.state == State.COMPLETED ? 1F : 0F;
            }

            return Math.min(1F, Math.max(0F, (float) this.processed / (float) this.total));
        }

        public boolean isBusy()
        {
            return this.state == State.SCANNING || this.state == State.RUNNING;
        }
    }

    private final AtomicReference<Snapshot> snapshot = new AtomicReference<>(
        new Snapshot(State.IDLE, null, 0, 0, 0, 0, 0, 0, "", "", "")
    );
    private final AtomicBoolean cancelRequested = new AtomicBoolean(false);

    public Snapshot getSnapshot()
    {
        return this.snapshot.get();
    }

    public boolean isBusy()
    {
        return this.snapshot.get().isBusy();
    }

    public void cancel()
    {
        this.cancelRequested.set(true);
    }

    public synchronized boolean scanAsync(Path gameFolder, Path assetsFolder)
    {
        if (this.isBusy())
        {
            return false;
        }

        this.cancelRequested.set(false);
        this.snapshot.set(new Snapshot(State.SCANNING, null, 0, 0, 0, 0, 0, 0, "", "", ""));

        Thread worker = new Thread(() ->
        {
            try
            {
                WorldFilmScanner.ScanResult result = WorldFilmScanner.scanAll(gameFolder, assetsFolder);

                if (this.cancelRequested.get())
                {
                    this.snapshot.set(new Snapshot(State.CANCELLED, result, 0, 0, 0, 0, 0, 0, "", "", ""));
                }
                else
                {
                    this.snapshot.set(new Snapshot(State.READY, result, 0, 0, 0, 0, 0, 0, "", "", ""));
                }
            }
            catch (Exception exception)
            {
                String message = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();

                this.snapshot.set(new Snapshot(State.FAILED, null, 0, 0, 0, 0, 0, 0, "", "", message));
            }
        }, "BBS-CML2-Film-Scanner");

        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY + 1);
        worker.start();

        return true;
    }

    public synchronized boolean startAsync(WorldFilmScanner.ScanResult scan, boolean includeAmbiguous, boolean unifyRotations)
    {
        if (this.isBusy() || scan == null)
        {
            return false;
        }

        List<WorldFilmScanner.FilmEntry> queue = new ArrayList<>(scan.legacyFilms());

        if (includeAmbiguous)
        {
            queue.addAll(scan.ambiguousFilms());
        }

        int total = queue.size();

        if (total == 0)
        {
            this.snapshot.set(new Snapshot(State.COMPLETED, scan, 0, 0, 0, 0, 0, 0, "", "", ""));

            return true;
        }

        this.cancelRequested.set(false);
        this.snapshot.set(new Snapshot(State.RUNNING, scan, 0, total, 0, 0, 0, 0, "", "", ""));

        Thread worker = new Thread(() -> this.runGradual(scan, queue, includeAmbiguous, unifyRotations), "BBS-CML2-Gradual-Converter");

        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY + 1);
        worker.start();

        return true;
    }

    private void runGradual(
        WorldFilmScanner.ScanResult scan,
        List<WorldFilmScanner.FilmEntry> queue,
        boolean includeAmbiguous,
        boolean unifyRotations
    )
    {
        int total = queue.size();
        int processed = 0;
        int converted = 0;
        int skipped = 0;
        int failed = 0;
        int warnings = 0;

        for (WorldFilmScanner.FilmEntry entry : queue)
        {
            if (this.cancelRequested.get())
            {
                this.snapshot.set(new Snapshot(State.CANCELLED, scan, processed, total, converted, skipped, failed, warnings, "", "", ""));

                return;
            }

            this.snapshot.set(new Snapshot(
                State.RUNNING, scan, processed, total, converted, skipped, failed, warnings,
                entry.scopeName(), entry.filmId(), ""
            ));

            try
            {
                FilmConversionIO.ConversionOutcome outcome = FilmConversionIO.convertInPlace(entry, includeAmbiguous, unifyRotations);

                if (outcome.status() == FilmConversionIO.Status.CONVERTED)
                {
                    converted++;
                    warnings += outcome.warnings();
                }
                else
                {
                    skipped++;
                }
            }
            catch (Exception ignored)
            {
                failed++;
            }

            processed++;

            this.snapshot.set(new Snapshot(
                State.RUNNING, scan, processed, total, converted, skipped, failed, warnings,
                entry.scopeName(), entry.filmId(), ""
            ));

            /* Cooperative pacing between films to prevent disk/CPU spikes and client lag. */
            Thread.yield();

            if (processed < total && !this.cancelRequested.get())
            {
                try
                {
                    Thread.sleep(PACING_DELAY_MS);
                }
                catch (InterruptedException interrupted)
                {
                    Thread.currentThread().interrupt();
                    this.snapshot.set(new Snapshot(State.CANCELLED, scan, processed, total, converted, skipped, failed, warnings, "", "", ""));

                    return;
                }
            }
        }

        this.snapshot.set(new Snapshot(State.COMPLETED, scan, processed, total, converted, skipped, failed, warnings, "", "", ""));
    }
}

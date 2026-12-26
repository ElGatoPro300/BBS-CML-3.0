package mchorse.bbs_mod.film.converter.io;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Low-priority background worker that scans and converts the films of CML 2.0 and BBS FS gradually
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
    private volatile List<PresetScanner.PresetEntry> presets = List.of();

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

    /** The presets the last scan found, next to its films. */
    public List<PresetScanner.PresetEntry> getPresets()
    {
        return this.presets;
    }

    public synchronized boolean scanAsync(Path gameFolder, Path assetsFolder, Path settingsFolder)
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

                /* Set before the state turns ready, which is when it is read */
                this.presets = List.copyOf(PresetScanner.scan(settingsFolder, assetsFolder));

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

    /** A file to convert: what it is called while it is converted, and the conversion. */
    private record Job(String scope, String name, Callable<FilmConversionIO.ConversionOutcome> conversion)
    {}

    /** Converts the films and the presets that were picked, and only those. */
    public synchronized boolean startAsync(
        WorldFilmScanner.ScanResult scan,
        List<WorldFilmScanner.FilmEntry> films,
        List<PresetScanner.PresetEntry> pickedPresets,
        boolean unifyRotations
    )
    {
        if (this.isBusy() || scan == null)
        {
            return false;
        }

        List<Job> queue = new ArrayList<>();

        for (WorldFilmScanner.FilmEntry film : films)
        {
            queue.add(new Job(film.scopeName(), film.filmId(), () -> FilmConversionIO.convertInPlace(film, true, unifyRotations)));
        }

        for (PresetScanner.PresetEntry preset : pickedPresets)
        {
            queue.add(new Job(preset.type().id, preset.name(), () -> PresetConversionIO.convertInPlace(preset, unifyRotations)));
        }

        int total = queue.size();

        if (total == 0)
        {
            this.snapshot.set(new Snapshot(State.COMPLETED, scan, 0, 0, 0, 0, 0, 0, "", "", ""));

            return true;
        }

        this.cancelRequested.set(false);
        this.snapshot.set(new Snapshot(State.RUNNING, scan, 0, total, 0, 0, 0, 0, "", "", ""));

        Thread worker = new Thread(() -> this.runGradual(scan, queue), "BBS-CML2-Gradual-Converter");

        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY + 1);
        worker.start();

        return true;
    }

    private void runGradual(WorldFilmScanner.ScanResult scan, List<Job> queue)
    {
        int total = queue.size();
        int processed = 0;
        int converted = 0;
        int skipped = 0;
        int failed = 0;
        int warnings = 0;

        for (Job entry : queue)
        {
            if (this.cancelRequested.get())
            {
                this.snapshot.set(new Snapshot(State.CANCELLED, scan, processed, total, converted, skipped, failed, warnings, "", "", ""));

                return;
            }

            this.snapshot.set(new Snapshot(
                State.RUNNING, scan, processed, total, converted, skipped, failed, warnings,
                entry.scope(), entry.name(), ""
            ));

            try
            {
                FilmConversionIO.ConversionOutcome outcome = entry.conversion().call();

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
                entry.scope(), entry.name(), ""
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

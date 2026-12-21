package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.FilmResolution;

import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;

import java.io.IOException;
import java.util.List;

/**
 * Two steps of the world export of a film: {@link #capture} reads what is needed from the game (on the game thread,
 * quick), {@link Plan#bake} does the heavy work with no game access (any thread).
 */
public final class FilmWorldCapture
{
    private FilmWorldCapture()
    {}

    public static final class Plan
    {
        private final BlockSnapshot snapshot;
        private final List<CameraSample> samples;
        private final List<ReplayAnchors.Anchor> anchors;
        private final WorldExportSettings settings;
        private final double aspect;
        private final WorldBaker.Source source;
        private final boolean capped;

        Plan(BlockSnapshot snapshot, List<CameraSample> samples, List<ReplayAnchors.Anchor> anchors, WorldExportSettings settings,
            double aspect, WorldBaker.Source source, boolean capped)
        {
            this.snapshot = snapshot;
            this.samples = samples;
            this.anchors = anchors;
            this.settings = settings;
            this.aspect = aspect;
            this.source = source;
            this.capped = capped;
        }

        public WorldBaker.Result bake() throws IOException
        {
            WorldBaker.Result result = WorldBaker.bake(this.snapshot, this.samples, this.anchors, this.settings, this.aspect, this.source);

            if (this.capped)
            {
                result.warnings().add("incomplete_world");
            }

            return result;
        }
    }

    /** @return the plan, or null when there is no world to read (not in a world) */
    public static Plan capture(Film film)
    {
        ClientWorld world = MinecraftClient.getInstance().world;

        if (world == null)
        {
            return null;
        }

        /* A copy: the film can be edited while the export runs on another thread */
        WorldExportSettings settings = new WorldExportSettings();

        settings.fromData(film.worldExport.toData());

        int interval = settings.sampleInterval.get();
        List<CameraSample> samples = CameraSampler.sample(film.camera, interval);
        List<ReplayAnchors.Anchor> anchors = ReplayAnchors.collect(film, interval, film.camera.calculateDuration());
        ClientWorldSnapshotter.Capture capture = ClientWorldSnapshotter.capture(world, samples, anchors, settings.maxDistance.get(), settings.padding.get());
        FilmResolution size = film.resolution;
        double aspect = size.isConfigured() ? size.width.get() / (double) size.height.get() : 16D / 9D;
        WorldBaker.Source source = new WorldBaker.Source(world.getRegistryKey().getValue().toString(),
            SharedConstants.getGameVersion().getSaveVersion().getId(), film.getId(), System.currentTimeMillis());

        return new Plan(capture.snapshot(), samples, anchors, settings, aspect, source, capture.capped());
    }
}

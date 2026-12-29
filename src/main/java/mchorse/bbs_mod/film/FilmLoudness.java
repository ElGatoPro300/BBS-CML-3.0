package mchorse.bbs_mod.film;

import mchorse.bbs_mod.audio.Loudness;
import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.film.variables.SoundLevels;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;

import java.util.function.Function;

/** How loud the audio clips of a film are at a tick. The same tick always gives the same, so a recorded video is like the preview. */
public final class FilmLoudness implements SoundLevels
{
    private static final double TICKS = 20D;

    private final Film film;
    private final Function<Link, Loudness> files;

    /** @param files the loudness of a file, or null while it is not known */
    public FilmLoudness(Film film, Function<Link, Loudness> files)
    {
        this.film = film;
        this.files = files;
    }

    /** A chosen file that no clip plays sounds from the start of the film. */
    @Override
    public double get(double tick, Link file, SoundBand band, double smoothing)
    {
        double energy = 0D;
        boolean found = false;

        for (Clip clip : this.film.camera.get())
        {
            if (!(clip instanceof AudioClip audio) || !clip.enabled.get() || audio.audio.get() == null || (file != null && !file.equals(audio.audio.get())))
            {
                continue;
            }

            double passed = tick - clip.tick.get();

            found = true;

            if (passed >= 0D && passed < clip.duration.get())
            {
                double level = this.measure(audio.audio.get(), band, (audio.offset.get() + passed) / TICKS, smoothing) * Math.min(1F, audio.volume.get());

                energy += level * level;
            }
        }

        return file != null && !found ? this.measure(file, band, tick / TICKS, smoothing) : Math.min(1D, Math.sqrt(energy));
    }

    private double measure(Link file, SoundBand band, double seconds, double smoothing)
    {
        Loudness loudness = this.files.apply(file);

        return loudness == null ? 0D : loudness.get(band, seconds, smoothing);
    }
}

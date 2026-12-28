package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.audio.Wave;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorKeyframe;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorLoudness;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorProject;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorTimeline;
import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorValue;

import java.util.HashMap;
import java.util.Map;

/** Measures the sounds of a project for the objects that move with them. */
final class MineimatorVisualizer implements MineimatorLoudness
{
    private static final int LEVELS = 60;
    /** The seconds it takes to follow a sound with all of the smoothing. */
    private static final double SLOWEST = 0.25D;

    private final MineimatorProject project;
    private final MineimatorSounds sounds;
    /** The energy of each part of a second of a sound; the loudest one is 1. */
    private final Map<MineimatorSounds.Sound, double[]> energies = new HashMap<>();

    MineimatorVisualizer(MineimatorProject project, MineimatorSounds sounds)
    {
        this.project = project;
        this.sounds = sounds;
    }

    @Override
    public double at(MineimatorTimeline audio, double seconds, double smoothing)
    {
        MineimatorKeyframe last = null;

        for (MineimatorKeyframe keyframe : audio.keyframes())
        {
            if (keyframe.frame() / this.project.tempo() <= seconds)
            {
                last = keyframe;
            }
        }

        MineimatorSounds.Sound sound = last == null || audio.hidden() ? null : this.sounds.get(audio, last);

        if (sound == null || sound.seconds() <= 0D)
        {
            return 0D;
        }

        double start = MineimatorSounds.getNumber(audio, last, MineimatorValue.SOUND_START);
        double passed = seconds - last.frame() / this.project.tempo();

        if (passed >= sound.seconds() + MineimatorSounds.getNumber(audio, last, MineimatorValue.SOUND_END) - start)
        {
            return 0D;
        }

        double at = (start / MineimatorSounds.getNumber(audio, last, MineimatorValue.SOUND_PITCH) + passed) % sound.seconds();

        return this.measure(sound, at, smoothing) * Math.min(1D, MineimatorSounds.getNumber(audio, last, MineimatorValue.SOUND_VOLUME));
    }

    private double measure(MineimatorSounds.Sound sound, double at, double smoothing)
    {
        double[] levels = this.energies.computeIfAbsent(sound, (key) -> read(this.sounds.read(key)));
        int end = Math.min(levels.length, (int) (at * LEVELS) + 1);
        int start = Math.max(0, end - Math.max(1, (int) Math.round(smoothing * SLOWEST * LEVELS)));
        double energy = 0D;

        for (int i = start; i < end; i++)
        {
            energy += levels[i];
        }

        return end <= start ? 0D : Math.sqrt(energy / (end - start));
    }

    private static double[] read(Wave wave)
    {
        if (wave == null)
        {
            return new double[0];
        }

        Wave samples = wave.getBytesPerSample() == 2 ? wave : wave.convertTo16();
        int count = samples.data.length / 2;
        int size = Math.max(1, samples.sampleRate * samples.numChannels / LEVELS);
        double[] energies = new double[(count + size - 1) / size];
        double most = 0D;

        for (int i = 0; i < count; i++)
        {
            double sample = (short) (samples.data[i * 2] & 0xFF | samples.data[i * 2 + 1] << 8) / 32768D;

            energies[i / size] += sample * sample / size;
        }

        for (double energy : energies)
        {
            most = Math.max(most, energy);
        }

        for (int i = 0; most > 0D && i < energies.length; i++)
        {
            energies[i] /= most;
        }

        return energies;
    }
}

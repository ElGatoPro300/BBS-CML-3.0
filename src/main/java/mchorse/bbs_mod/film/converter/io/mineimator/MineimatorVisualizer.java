package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.audio.Loudness;
import mchorse.bbs_mod.audio.SoundBand;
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
    private final MineimatorProject project;
    private final MineimatorSounds sounds;
    private final Map<MineimatorSounds.Sound, Loudness> measured = new HashMap<>();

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

        Loudness loudness = this.measured.computeIfAbsent(sound, (key) -> Loudness.create(this.sounds.read(key)));

        return loudness.get(SoundBand.ALL, at, smoothing) * Math.min(1D, MineimatorSounds.getNumber(audio, last, MineimatorValue.SOUND_VOLUME));
    }
}

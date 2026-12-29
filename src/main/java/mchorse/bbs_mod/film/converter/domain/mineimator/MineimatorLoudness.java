package mchorse.bbs_mod.film.converter.domain.mineimator;

/** How loud the sounds of a project are, which is what the visualizer of an object moves with. */
public interface MineimatorLoudness
{
    MineimatorLoudness SILENCE = (audio, seconds, smoothing) -> 0D;

    /**
     * @param audio the object whose keyframes play the sounds
     * @param smoothing 0 to follow every beat, and 1 to go after them slowly
     * @return 0 for silence and 1 for the loudest of the sound
     */
    double at(MineimatorTimeline audio, double seconds, double smoothing);
}

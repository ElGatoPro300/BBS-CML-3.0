package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.resources.Link;

/** How loud what sounds is. */
public interface SoundLevels
{
    /** How slowly it is followed when nothing else is said, as in the formulas. */
    float SMOOTHING = 0.3F;

    SoundLevels SILENCE = (tick, file, band, smoothing) -> 0D;

    /**
     * From 0 to 1.
     *
     * @param file only that file, or null for everything
     * @param smoothing from 0 to 1, how slowly it follows the sound
     */
    double get(double tick, Link file, SoundBand band, double smoothing);
}

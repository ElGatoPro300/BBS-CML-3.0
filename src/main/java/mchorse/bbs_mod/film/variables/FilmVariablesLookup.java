package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.resources.Link;

import java.util.List;

/**
 * What a formula context asks of the variables timeline at one tick: the value of
 * {@code bbs.local.<name>} or {@code bbs.global.<name>}. Every value is a double
 * (an int track is widened where it is read). A name that is not there, a
 * variable the context cannot read (a global with no film, a local with no host) and a name that is not a timeline
 * variable at all give {@code 0} and are noted in {@link #missing()}: a lookup never throws.
 * Zero-UI.
 */
public interface FilmVariablesLookup
{
    /** A lookup with no variables: every name is missing. */
    FilmVariablesLookup NONE = new FilmVariablesLookup()
    {
        @Override
        public boolean has(String formulaName)
        {
            return false;
        }

        @Override
        public double value(String formulaName)
        {
            return 0D;
        }

        @Override
        public List<String> missing()
        {
            return List.of();
        }
    };

    /** Whether the context can read that variable (it does not note anything as missing). */
    boolean has(String formulaName);

    /**
     * How loud the sound of the film is at the tick of the lookup, from 0 to 1 (see {@link SoundLevels}); nothing sounds out of a
     * film. A formula reads it as {@code sound}, {@code sound.low}, {@code sound.mid} and {@code sound.high}.
     */
    default double sound(Link file, SoundBand band, double smoothing)
    {
        return 0D;
    }

    /** The value of the variable at the tick of the lookup, or {@code 0} when it cannot be read. */
    double value(String formulaName);

    /**
     * The names asked for since the lookup was made that could not be read, in the order they were first asked, each once. The
     * consumers (VT3) turn them into the warning; the lookup itself says nothing.
     */
    List<String> missing();
}

package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.resources.Link;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the tracks of the variables timeline at a tick for one host: the local tracks of the host (the replay whose
 * evaluation is running, never the one selected in the editor) and the global tracks of the film. Either store may be
 * {@code null}: a context with no host reads no locals (the camera Math clip), one with no film reads no globals (a state
 * played in the live world).
 *
 * <p>{@link #at(double)} gives the lookup of a tick. The values of one tick are sampled once per name and kept, and the
 * lookup of the last tick is kept too, so asking for the same tick again costs nothing. The caches follow the tracks at
 * the moment the lookup is made, not afterwards: a runtime that evaluates a frame makes its resolver for that frame
 * (cheap: nothing is sampled until a name is asked), and an editor that changes the tracks while the resolver lives calls
 * {@link #invalidate()}.</p>
 *
 * <p>The tick is the film tick, with its fraction when the host passes one (the transition). Every value is a double; an
 * int track is widened here. A track without keys reads {@code 0}, before its first key it holds the first value and
 * after its last key the last one. Zero-UI.</p>
 */
public final class FilmVariablesResolver
{
    private final VariableTracks locals;
    private final VariableTracks globals;
    private final SoundLevels sounds;

    private Sample sample;
    private double sampleTick;

    /**
     * @param locals  the local tracks of the host, or {@code null} when the context has none
     * @param globals the global tracks of the film, or {@code null} when there is no film
     */
    public FilmVariablesResolver(VariableTracks locals, VariableTracks globals)
    {
        this(locals, globals, SoundLevels.SILENCE);
    }

    /** @param sounds how loud the film is */
    public FilmVariablesResolver(VariableTracks locals, VariableTracks globals, SoundLevels sounds)
    {
        this.sounds = sounds;
        this.locals = locals;
        this.globals = globals;
    }

    /** The lookup of a tick; the same object while the tick is the same (and {@link #invalidate()} was not called). */
    public FilmVariablesLookup at(double tick)
    {
        if (this.sample == null || Double.compare(this.sampleTick, tick) != 0)
        {
            this.sample = new Sample(tick);
            this.sampleTick = tick;
        }

        return this.sample;
    }

    /** Forgets the tick that is kept: the next {@link #at(double)} samples the tracks again. */
    public void invalidate()
    {
        this.sample = null;
    }

    /** The tracks that were readable when the lookup was made, by formula name. */
    private Map<String, VariableTrack> index()
    {
        Map<String, VariableTrack> index = new HashMap<>();

        this.index(index, VariableScope.LOCAL, this.locals);
        this.index(index, VariableScope.GLOBAL, this.globals);

        return index;
    }

    private void index(Map<String, VariableTrack> index, VariableScope scope, VariableTracks tracks)
    {
        if (tracks == null)
        {
            return;
        }

        for (VariableTrack track : tracks.validTracks())
        {
            index.put(scope.formulaName(track.getName()), track);
        }
    }

    private final class Sample implements FilmVariablesLookup
    {
        private final double tick;
        private final Map<String, VariableTrack> tracks = FilmVariablesResolver.this.index();
        private final Map<String, Double> values = new HashMap<>();
        private final Set<String> missing = new LinkedHashSet<>();

        Sample(double tick)
        {
            this.tick = tick;
        }

        @Override
        public boolean has(String formulaName)
        {
            return formulaName != null && (this.tracks.containsKey(formulaName) || SoundBand.of(formulaName) != null);
        }

        /** Not kept: the clips change without the tracks knowing, and a file may still be being measured. */
        @Override
        public double sound(Link file, SoundBand band, double smoothing)
        {
            return FilmVariablesResolver.this.sounds.get(this.tick, file, band, smoothing);
        }

        @Override
        public double value(String formulaName)
        {
            if (formulaName == null)
            {
                return 0D;
            }

            SoundBand band = SoundBand.of(formulaName);

            if (band != null)
            {
                return this.sound(null, band, SoundLevels.SMOOTHING);
            }

            Double cached = this.values.get(formulaName);

            if (cached != null)
            {
                return cached;
            }

            VariableTrack track = this.tracks.get(formulaName);

            if (track == null)
            {
                this.missing.add(formulaName);

                return 0D;
            }

            double value = track.sample(this.tick);

            this.values.put(formulaName, value);

            return value;
        }

        @Override
        public List<String> missing()
        {
            return new ArrayList<>(this.missing);
        }
    }
}

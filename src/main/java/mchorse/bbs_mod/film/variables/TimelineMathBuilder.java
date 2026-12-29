package mchorse.bbs_mod.film.variables;

import mchorse.bbs_mod.audio.SoundBand;
import mchorse.bbs_mod.math.MathBuilder;
import mchorse.bbs_mod.math.Variable;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A math engine that can name the variables of the timeline: {@code bbs.local.<id>} and {@code bbs.global.<id>}, and the loudness of
 * the film: {@code sound}, {@code sound.low}, {@code sound.mid} and {@code sound.high}. The variable is
 * created when a formula names it (any well formed name, whether or not a track exists, so a track made later is picked up
 * without compiling again) and the caller fills them from a {@link FilmVariablesLookup} before evaluating. The one place that
 * knows how a formula reaches the timeline: the Modifier Math profile, the Variables rules, the field expressions of the
 * modifier parameters and the camera Math clip all build on it. Zero-UI, not thread-safe.
 */
public class TimelineMathBuilder extends MathBuilder
{
    /** The timeline variables the formulas have named, by formula name. */
    private final Map<String, Variable> timelineVariables = new LinkedHashMap<>();

    @Override
    protected Variable getVariable(String name)
    {
        Variable variable = super.getVariable(name);

        if (variable == null && (VariableScope.of(name) != null || SoundBand.of(name) != null))
        {
            variable = this.register(name);
            this.timelineVariables.put(name, variable);
        }

        return variable;
    }

    /** The timeline variables the formulas parsed so far have named, by formula name. */
    public Map<String, Variable> getTimelineVariables()
    {
        return this.timelineVariables;
    }

    /**
     * Sets every timeline variable a formula has named to its value in a lookup. A name the lookup cannot read reads 0 and the
     * lookup notes it as missing.
     */
    public void load(FilmVariablesLookup lookup)
    {
        for (Map.Entry<String, Variable> entry : this.timelineVariables.entrySet())
        {
            entry.getValue().set(lookup.value(entry.getKey()));
        }
    }
}

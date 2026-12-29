package mchorse.bbs_mod.modifiers.runtime;

import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.modifiers.effects.ModifierEnv;
import mchorse.bbs_mod.modifiers.model.Modifier;

import java.util.Set;
import java.util.function.Supplier;

/**
 * A capability whose modifiers fill a table of the form (its colours, its outlines): what a modifier implements to take part, and how the table is
 * made, written and closed. It is made by {@link ModifierCapabilities#register}, and it is the key its table is read with
 * ({@link ModifierCapabilityTables#get}). The collector knows nothing else about any of them. Zero-UI.
 *
 * @param <R> what the draws read
 */
public final class ModifierCapability<R>
{
    /**
     * What is the same for the whole collection of a form.
     *
     * @param limits   the sizes the colour shader was compiled with
     * @param realTick the tick of the original when the form is a copy, or the one of the form: a modifier whose tick is behind it is held or
     *                 delayed, which matters to what runs on the wall clock
     * @param visited  the modifiers that took part until now, by instance id: what comes before the one that is asked in the order of the stack
     */
    public record Pass(Form form, ColorLimits limits, float realTick, Set<String> visited)
    {}

    /** Writes one modifier on the table. It is called in the order of the stack, and only for a modifier that is on. */
    @FunctionalInterface
    public interface Contributor<M, T>
    {
        void contribute(M modifier, T table, ModifierStackPlace place, ModifierEnv env, Pass pass);
    }

    /** Turns the table into what the draws read, or into {@code null} when it says nothing. */
    @FunctionalInterface
    public interface Finisher<T, R>
    {
        R finish(T table, Pass pass);
    }

    /** The parts, with the types they share. */
    private record Parts<M, T, R>(Class<M> marker, Supplier<T> table, Contributor<M, T> contributor, Finisher<T, R> finisher)
    {
        private Collector<R> open()
        {
            return new Collector<>()
            {
                private final T table = Parts.this.table.get();

                @Override
                public void add(Modifier modifier, ModifierStackPlace place, ModifierEnv env, Pass pass)
                {
                    Parts.this.contributor.contribute(Parts.this.marker.cast(modifier), this.table, place, env, pass);
                }

                @Override
                public R finish(Pass pass)
                {
                    return Parts.this.finisher.finish(this.table, pass);
                }
            };
        }
    }

    /** The table of one form while it is being filled. */
    interface Collector<R>
    {
        void add(Modifier modifier, ModifierStackPlace place, ModifierEnv env, Pass pass);

        R finish(Pass pass);
    }

    private final String id;
    private final int index;
    private final Parts<?, ?, R> parts;

    <M, T> ModifierCapability(String id, int index, Class<M> marker, Supplier<T> table, Contributor<M, T> contributor, Finisher<T, R> finisher)
    {
        this.id = id;
        this.index = index;
        this.parts = new Parts<>(marker, table, contributor, finisher);
    }

    public String id()
    {
        return this.id;
    }

    /** The place of its table among the ones of a form. */
    int index()
    {
        return this.index;
    }

    boolean accepts(Class<?> modifier)
    {
        return this.parts.marker().isAssignableFrom(modifier);
    }

    Collector<R> open()
    {
        return this.parts.open();
    }

    @Override
    public String toString()
    {
        return "ModifierCapability[" + this.id + "]";
    }
}

package mchorse.bbs_mod.film.variables;

import java.util.function.Supplier;

/**
 * The variables of the timeline as one host sees them, kept for as long as the host lives: its own local tracks and the global
 * tracks of its film (either may be absent). It makes the {@link FilmVariablesResolver} of the moment: the resolver is made again
 * when a store is another one (a replay moved to another film) or one of them has changed (a key edited, a track added, renamed or
 * removed: {@link VariableTracks#revision()}), so what a formula reads follows the editor without the runtime asking.
 * Zero-UI, not thread-safe.
 */
public final class HostVariables
{
    private final Supplier<VariableTracks> locals;
    private final Supplier<VariableTracks> globals;

    private FilmVariablesResolver resolver;
    private VariableTracks seenLocals;
    private VariableTracks seenGlobals;
    private long localRevision;
    private long globalRevision;

    /**
     * @param locals  the local tracks of the host, or one that gives {@code null} when it has none
     * @param globals the global tracks of the film, or one that gives {@code null} when it is in no film
     */
    public HostVariables(Supplier<VariableTracks> locals, Supplier<VariableTracks> globals)
    {
        this.locals = locals;
        this.globals = globals;
    }

    /** The lookup of a tick (film tick with its fraction): the same object while the tick and the tracks are the same. */
    public FilmVariablesLookup lookup(double tick)
    {
        VariableTracks locals = this.locals.get();
        VariableTracks globals = this.globals.get();
        long localRevision = locals == null ? -1L : locals.revision();
        long globalRevision = globals == null ? -1L : globals.revision();

        if (this.resolver == null || locals != this.seenLocals || globals != this.seenGlobals
            || localRevision != this.localRevision || globalRevision != this.globalRevision)
        {
            this.resolver = new FilmVariablesResolver(locals, globals);
            this.seenLocals = locals;
            this.seenGlobals = globals;
            this.localRevision = localRevision;
            this.globalRevision = globalRevision;
        }

        return this.resolver.at(tick);
    }
}

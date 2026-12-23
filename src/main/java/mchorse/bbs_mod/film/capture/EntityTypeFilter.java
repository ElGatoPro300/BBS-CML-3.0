package mchorse.bbs_mod.film.capture;

import java.util.Set;

/**
 * Which types of entities a take records when they appear: every one but the listed ones, or only those. The ids of a mod that is
 * not loaded are as good as any other. Pure Java.
 */
public record EntityTypeFilter(Mode mode, Set<String> types)
{
    /** Leaves nothing out. */
    public static final EntityTypeFilter EVERYTHING = new EntityTypeFilter(Mode.EXCLUDE, Set.of());

    public EntityTypeFilter
    {
        types = Set.copyOf(types);
    }

    public boolean accepts(String typeId)
    {
        return this.types.contains(typeId) == (this.mode == Mode.INCLUDE);
    }

    public enum Mode
    {
        EXCLUDE,
        INCLUDE
    }
}

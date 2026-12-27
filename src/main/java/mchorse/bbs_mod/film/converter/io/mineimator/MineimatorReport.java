package mchorse.bbs_mod.film.converter.io.mineimator;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What an import could not take from a project, by the reason. */
public final class MineimatorReport
{
    public enum Reason
    {
        /** A file of the project that is not there or cannot be read. */
        MISSING_FILE,
        /** A model that this mod does not have. */
        MODEL,
        /** An object of a kind that has nothing like it here. */
        OBJECT,
        /** An object that a parent skews, which is only approximate. */
        SKEWED,
        /** A sound that could not be converted: that needs FFmpeg. */
        SOUND;
    }

    private final Map<Reason, Set<String>> names = new EnumMap<>(Reason.class);

    void add(Reason reason, String name)
    {
        this.names.computeIfAbsent(reason, (key) -> new LinkedHashSet<>()).add(name);
    }

    public boolean isEmpty()
    {
        return this.names.isEmpty();
    }

    /** The names of what was lost for a reason, without repeating them. */
    public List<String> get(Reason reason)
    {
        return new ArrayList<>(this.names.getOrDefault(reason, Set.of()));
    }
}

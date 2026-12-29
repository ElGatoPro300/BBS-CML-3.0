package mchorse.bbs_mod.film.converter.io.mineimator;

import mchorse.bbs_mod.film.converter.domain.mineimator.MineimatorFeature;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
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
        SOUND,
        /** A value that this version does not know. */
        UNKNOWN
    }

    private final Map<Reason, Set<String>> names = new EnumMap<>(Reason.class);
    /** The names of the objects that use each thing this import does not take: none when it is the project itself. */
    private final Map<MineimatorFeature, Set<String>> features = new EnumMap<>(MineimatorFeature.class);

    void add(Reason reason, String name)
    {
        this.names.computeIfAbsent(reason, (key) -> new LinkedHashSet<>()).add(name);
    }

    void addFeature(MineimatorFeature feature, String name)
    {
        Set<String> names = this.features.computeIfAbsent(feature, (key) -> new LinkedHashSet<>());

        if (name != null)
        {
            names.add(name);
        }
    }

    /** The features of a group that were lost, with the names of the objects that use them. */
    public Map<MineimatorFeature, List<String>> getFeatures(MineimatorFeature.Group group)
    {
        Map<MineimatorFeature, List<String>> lost = new LinkedHashMap<>();

        this.features.forEach((feature, names) ->
        {
            if (feature.group == group)
            {
                lost.put(feature, new ArrayList<>(names));
            }
        });

        return lost;
    }

    public boolean isEmpty()
    {
        return this.names.isEmpty() && this.features.isEmpty();
    }

    /** The names of what was lost for a reason, without repeating them. */
    public List<String> get(Reason reason)
    {
        return new ArrayList<>(this.names.getOrDefault(reason, Set.of()));
    }
}

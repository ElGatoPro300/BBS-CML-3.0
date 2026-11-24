package mchorse.bbs_mod.modifiers.overrides;

import mchorse.bbs_mod.modifiers.instances.ExposedVariable.ValueType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The overrides in force for one evaluation (typically one instance of a
 * generator at one tick). Rules (Variables modifier) fill it; resolvers apply
 * it on top of default and keys. A target is a value of one modifier instance:
 * a parameter ({@code owner} = the modifier, {@code id} = the param id) or an
 * instance variable ({@code owner} = the generator, {@code id} = the variable).
 * Overrides of a target accumulate in the order they were added; a stopped
 * target ignores later ones (the "stop here if it matches" flag of a rule).
 * Mutable, not thread-safe; create one per evaluation. Zero-UI.
 */
public final class ModifierOverrides
{
    private record Entry(OverrideOp op, double value)
    {
    }

    private record SetEntry(SetOp op, Set<String> members)
    {
    }

    private final Map<String, List<Entry>> entries = new HashMap<>();
    private final Map<String, List<SetEntry>> sets = new HashMap<>();
    private final Map<String, String> links = new HashMap<>();
    private final Set<String> stopped = new HashSet<>();
    /* The ids that have an entry for some owner: a lookup by id that misses allocates nothing */
    private final Set<String> usedIds = new HashSet<>();

    public static String key(String owner, String id)
    {
        return owner + "\u0000" + id;
    }

    /**
     * @return {@code false} when the target is stopped and the override was ignored
     */
    public boolean add(String owner, String id, OverrideOp op, double value)
    {
        String key = key(owner, id);

        if (op == null || this.stopped.contains(key))
        {
            return false;
        }

        this.entries.computeIfAbsent(key, (k) -> new ArrayList<>()).add(new Entry(op, value));
        this.usedIds.add(id);

        return true;
    }

    /**
     * Set override (the bones of a Limbs modifier). Accumulates like the numeric
     * ones and obeys {@link #stop}.
     *
     * @return {@code false} when the target is stopped and the override was ignored
     */
    public boolean addSet(String owner, String id, SetOp op, Set<String> members)
    {
        String key = key(owner, id);

        if (op == null || members == null || this.stopped.contains(key))
        {
            return false;
        }

        this.sets.computeIfAbsent(key, (k) -> new ArrayList<>()).add(new SetEntry(op, Set.copyOf(members)));

        return true;
    }

    /** Ids of the numeric targets of {@code owner} that start with {@code prefix}, in the order they were first set. */
    public List<String> ids(String owner, String prefix)
    {
        String start = key(owner, prefix);
        List<String> ids = new ArrayList<>();

        for (String key : this.entries.keySet())
        {
            if (key.startsWith(start))
            {
                ids.add(key.substring(owner.length() + 1));
            }
        }

        return ids;
    }

    /** @return every member the set rules of the target name (in or out), empty when there is none: the limbs a rule may bring in */
    public Set<String> setMembers(String owner, String id)
    {
        List<SetEntry> list = this.sets.get(key(owner, id));

        if (list == null)
        {
            return Set.of();
        }

        Set<String> members = new HashSet<>();

        for (SetEntry entry : list)
        {
            members.addAll(entry.members());
        }

        return members;
    }

    public boolean hasSet(String owner, String id)
    {
        return this.sets.containsKey(key(owner, id));
    }

    /**
     * Applies the set overrides of the target to the membership of one member
     * (a bone): {@code weight} is what the form default and the keys gave
     * (0..1); the result is that weight, 1 or 0.
     */
    public float applyMembership(String owner, String id, String member, float weight)
    {
        List<SetEntry> list = this.sets.get(key(owner, id));

        if (list == null)
        {
            return weight;
        }

        float value = weight;

        for (SetEntry entry : list)
        {
            boolean contains = entry.members().contains(member);

            switch (entry.op())
            {
                case SET:
                    value = contains ? 1F : 0F;

                    break;
                case ADD:
                    value = contains ? 1F : value;

                    break;
                default:
                    value = contains ? 0F : value;

                    break;
            }
        }

        return value;
    }

    /**
     * Resource (link) override: replaces the value; the last one wins and a
     * stopped target ignores it. No modifier exposes a link parameter yet.
     *
     * @return {@code false} when the target is stopped and the override was ignored
     */
    public boolean addLink(String owner, String id, String link)
    {
        String key = key(owner, id);

        if (link == null || this.stopped.contains(key))
        {
            return false;
        }

        this.links.put(key, link);

        return true;
    }

    public boolean hasLink(String owner, String id)
    {
        return this.links.containsKey(key(owner, id));
    }

    public String applyLink(String owner, String id, String base)
    {
        return this.links.getOrDefault(key(owner, id), base);
    }

    /** Later overrides of this target are ignored from now on. */
    public void stop(String owner, String id)
    {
        this.stopped.add(key(owner, id));
    }

    public boolean isStopped(String owner, String id)
    {
        return this.stopped.contains(key(owner, id));
    }

    public boolean has(String owner, String id)
    {
        return this.entries.containsKey(key(owner, id));
    }

    /** Whether some owner has a numeric entry for {@code id}: a cheap test before {@link #has} on a hot path. */
    public boolean hasId(String id)
    {
        return this.usedIds.contains(id);
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty() && this.sets.isEmpty() && this.links.isEmpty();
    }

    public void clear()
    {
        this.entries.clear();
        this.sets.clear();
        this.links.clear();
        this.stopped.clear();
        this.usedIds.clear();
    }

    /** Applies the target's overrides, in order, to {@code base}. */
    public double apply(String owner, String id, ValueType type, double base)
    {
        return this.apply(owner, id, type, base, 0);
    }

    /**
     * @param optionCount options of an enum target (0 = unknown)
     */
    public double apply(String owner, String id, ValueType type, double base, int optionCount)
    {
        List<Entry> list = this.entries.get(key(owner, id));

        if (list == null)
        {
            return base;
        }

        double value = base;

        for (Entry entry : list)
        {
            value = OverrideMath.apply(type, entry.op(), value, entry.value(), optionCount);
        }

        return value;
    }
}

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

    private final Map<String, List<Entry>> entries = new HashMap<>();
    private final Set<String> stopped = new HashSet<>();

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

        return true;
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

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    public void clear()
    {
        this.entries.clear();
        this.stopped.clear();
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

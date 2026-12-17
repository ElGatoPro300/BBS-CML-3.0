package mchorse.bbs_mod.film.capture.nbt;

import mchorse.bbs_mod.data.types.BaseType;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What changed between two flat NBT readings: the keys that are new or hold another value (an NBT type that
 * changed counts as another value), and the keys that are gone. Only these are written as keyframes, so a
 * change of one key never writes the others.
 */
public record FlatNbtDiff(Map<String, BaseType> changed, List<String> removed)
{
    /** Compares {@code previous} with {@code current}; either may be {@code null}, which counts as empty. */
    public static FlatNbtDiff compare(Map<String, BaseType> previous, Map<String, BaseType> current)
    {
        Map<String, BaseType> changed = new LinkedHashMap<>();
        List<String> removed = new ArrayList<>();

        if (current != null)
        {
            for (Map.Entry<String, BaseType> entry : current.entrySet())
            {
                BaseType before = previous == null ? null : previous.get(entry.getKey());

                if (before == null || !before.equals(entry.getValue()))
                {
                    changed.put(entry.getKey(), entry.getValue());
                }
            }
        }

        if (previous != null)
        {
            for (String key : previous.keySet())
            {
                if (current == null || !current.containsKey(key))
                {
                    removed.add(key);
                }
            }
        }

        return new FlatNbtDiff(changed, removed);
    }

    public boolean isEmpty()
    {
        return this.changed.isEmpty() && this.removed.isEmpty();
    }
}

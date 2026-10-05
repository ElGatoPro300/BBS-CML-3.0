package mchorse.bbs_mod.api;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Registry for migrating legacy or old unnamespaced property keys to namespaced ones.
 */
public class FormPropertyAliases
{
    private static final Map<String, String> ALIASES = new HashMap<>();

    public static synchronized void register(String oldName, String canonicalName)
    {
        Objects.requireNonNull(oldName, "Old property name");
        Objects.requireNonNull(canonicalName, "Canonical property name");

        if (oldName.isBlank() || canonicalName.isBlank() || oldName.equals(canonicalName))
        {
            throw new IllegalArgumentException("Property aliases must have distinct, nonempty names");
        }

        String previous = ALIASES.put(oldName, canonicalName);

        try
        {
            get(oldName);
        }
        catch (IllegalArgumentException e)
        {
            if (previous == null)
            {
                ALIASES.remove(oldName);
            }
            else
            {
                ALIASES.put(oldName, previous);
            }

            throw e;
        }
    }

    public static synchronized String get(String key)
    {
        if (!ALIASES.containsKey(key))
        {
            return key;
        }

        Set<String> visited = new HashSet<>();

        while (ALIASES.containsKey(key))
        {
            if (!visited.add(key))
            {
                throw new IllegalArgumentException("Cyclic property alias: " + key);
            }

            key = ALIASES.get(key);
        }

        return key;
    }

    /** Resolves full paths first, then their property leaf, preserving bodypart indices. */
    public static String resolvePath(String path)
    {
        String resolved = get(path);
        int separator = resolved.lastIndexOf('/');

        return separator < 0 ? resolved : resolved.substring(0, separator + 1) + get(resolved.substring(separator + 1));
    }

    public static synchronized boolean has(String key)
    {
        return ALIASES.containsKey(key);
    }
}

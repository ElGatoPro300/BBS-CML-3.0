package mchorse.bbs_mod.utils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Pure domain namespace cataloging and filtering for {@code namespace:path} registry IDs.
 */
public final class RegistryNamespaceCatalog
{
    public static final String NAMESPACE_ALL = "";
    public static final String NAMESPACE_MINECRAFT = "minecraft";

    public static String extractNamespace(String id)
    {
        if (id == null || id.isEmpty())
        {
            return NAMESPACE_MINECRAFT;
        }

        int colon = id.indexOf(':');

        return colon > 0 ? id.substring(0, colon) : NAMESPACE_MINECRAFT;
    }

    public static Map<String, Integer> countNamespaces(Collection<String> ids)
    {
        TreeMap<String, Integer> sorted = new TreeMap<>(String::compareToIgnoreCase);

        if (ids != null)
        {
            for (String id : ids)
            {
                String ns = extractNamespace(id);

                sorted.put(ns, sorted.getOrDefault(ns, 0) + 1);
            }
        }

        Map<String, Integer> ordered = new LinkedHashMap<>();

        if (sorted.containsKey(NAMESPACE_MINECRAFT))
        {
            ordered.put(NAMESPACE_MINECRAFT, sorted.remove(NAMESPACE_MINECRAFT));
        }

        ordered.putAll(sorted);

        return ordered;
    }

    public static List<String> filterByNamespace(Collection<String> ids, String namespace)
    {
        List<String> result = new ArrayList<>();

        if (ids == null)
        {
            return result;
        }

        boolean all = namespace == null || namespace.isEmpty();

        for (String id : ids)
        {
            if (all || extractNamespace(id).equalsIgnoreCase(namespace))
            {
                result.add(id);
            }
        }

        return result;
    }

    private RegistryNamespaceCatalog()
    {}
}

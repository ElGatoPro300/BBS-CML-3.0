package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure domain helpers for categorizing, filtering, and formatting structure template IDs
 * across custom assets, built-in Minecraft / datapack templates, and user favorites.
 */
public final class StructureCatalog
{
    public static final String CATEGORY_ALL = "";
    public static final String MINECRAFT_NAMESPACE = "minecraft";
    public static final String ASSETS_NAMESPACE = "assets";

    public enum Tab
    {
        CUSTOM,
        MINECRAFT,
        FAVORITES
    }

    public static String extractNamespace(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        int colon = id.indexOf(':');

        return colon > 0 ? id.substring(0, colon) : MINECRAFT_NAMESPACE;
    }

    public static String extractPath(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        int colon = id.indexOf(':');

        return colon >= 0 ? id.substring(colon + 1) : id;
    }

    /**
     * Derive a grouping category from a structure ID.
     * Vanilla entries group by their top-level folder (e.g. {@code village}, {@code trial_chambers});
     * non-vanilla datapack / mod entries include their namespace prefix so modded packs stand out.
     */
    public static String extractCategory(String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        String namespace = extractNamespace(id);
        String path = extractPath(id);
        int slash = path.indexOf('/');
        String group = slash > 0 ? path.substring(0, slash) : "";

        if (MINECRAFT_NAMESPACE.equals(namespace))
        {
            return group.isEmpty() ? MINECRAFT_NAMESPACE : group;
        }

        return group.isEmpty() ? namespace : namespace + ":" + group;
    }

    /**
     * Count entries per category in natural sorted order.
     */
    public static Map<String, Integer> countCategories(Collection<String> ids)
    {
        Map<String, Integer> unsorted = new LinkedHashMap<>();

        if (ids != null)
        {
            for (String id : ids)
            {
                String category = extractCategory(id);

                if (!category.isEmpty())
                {
                    unsorted.put(category, unsorted.getOrDefault(category, 0) + 1);
                }
            }
        }

        List<String> keys = new ArrayList<>(unsorted.keySet());

        keys.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        Map<String, Integer> sorted = new LinkedHashMap<>();

        for (String key : keys)
        {
            sorted.put(key, unsorted.get(key));
        }

        return sorted;
    }

    public static List<String> filterByCategory(Collection<String> ids, String category)
    {
        List<String> result = new ArrayList<>();

        if (ids == null)
        {
            return result;
        }

        boolean all = category == null || category.isEmpty();

        for (String id : ids)
        {
            if (all || category.equals(extractCategory(id)))
            {
                result.add(id);
            }
        }

        return result;
    }

    /**
     * Format a structure ID for list display. Strips redundant {@code minecraft:} or {@code assets:}
     * prefixes while keeping third-party mod namespaces visible.
     */
    public static String formatDisplayName(String id, boolean stripVanillaPrefix)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        if (stripVanillaPrefix && id.startsWith(MINECRAFT_NAMESPACE + ":"))
        {
            return id.substring(MINECRAFT_NAMESPACE.length() + 1);
        }

        return id;
    }

    /**
     * Convert a raw category identifier (e.g. {@code ancient_city} or {@code mymod:dungeons})
     * into a clean human-readable title.
     */
    public static String formatCategoryLabel(String category)
    {
        if (category == null || category.isEmpty())
        {
            return "";
        }

        int colon = category.indexOf(':');

        if (colon > 0)
        {
            String namespace = category.substring(0, colon);
            String group = category.substring(colon + 1);

            return namespace + " / " + titleCaseSegment(group);
        }

        return titleCaseSegment(category);
    }

    /**
     * Resolve which tab should open first when editing an existing structure ID.
     */
    public static Tab resolveInitialTab(String currentId, Collection<String> customIds, Collection<String> minecraftIds)
    {
        if (currentId == null || currentId.isEmpty())
        {
            return Tab.CUSTOM;
        }

        if (customIds != null && customIds.contains(currentId))
        {
            return Tab.CUSTOM;
        }

        if (minecraftIds != null && minecraftIds.contains(currentId))
        {
            return Tab.MINECRAFT;
        }

        return Tab.CUSTOM;
    }

    private static String titleCaseSegment(String segment)
    {
        String[] parts = segment.split("[_\\-]+");
        StringBuilder builder = new StringBuilder();

        for (String part : parts)
        {
            if (part.isEmpty())
            {
                continue;
            }

            if (builder.length() > 0)
            {
                builder.append(' ');
            }

            builder.append(Character.toUpperCase(part.charAt(0)));

            if (part.length() > 1)
            {
                builder.append(part.substring(1));
            }
        }

        return builder.length() > 0 ? builder.toString() : segment;
    }

    private StructureCatalog()
    {}
}

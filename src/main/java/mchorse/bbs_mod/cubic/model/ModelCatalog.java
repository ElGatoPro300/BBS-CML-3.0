package mchorse.bbs_mod.cubic.model;

import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure domain helpers for grouping and filtering model IDs by folder.
 */
public final class ModelCatalog
{
    public static final String FOLDER_ALL = "";
    public static final String FOLDER_ROOT = "/";

    public enum Tab
    {
        MODELS,
        FAVORITES
    }

    public static String extractFolder(String modelId)
    {
        if (modelId == null || modelId.isEmpty())
        {
            return FOLDER_ROOT;
        }

        int slash = modelId.indexOf('/');

        return slash > 0 ? modelId.substring(0, slash) : FOLDER_ROOT;
    }

    public static Map<String, Integer> countFolders(Collection<String> ids)
    {
        Map<String, Integer> unsorted = new LinkedHashMap<>();
        boolean hasSubfolder = false;

        if (ids != null)
        {
            for (String id : ids)
            {
                String folder = extractFolder(id);

                if (!FOLDER_ROOT.equals(folder))
                {
                    hasSubfolder = true;
                }

                unsorted.put(folder, unsorted.getOrDefault(folder, 0) + 1);
            }
        }

        if (!hasSubfolder)
        {
            return Map.of();
        }

        List<String> keys = new ArrayList<>(unsorted.keySet());

        keys.sort((a, b) ->
        {
            if (FOLDER_ROOT.equals(a)) return -1;
            if (FOLDER_ROOT.equals(b)) return 1;

            return NaturalOrderComparator.compare(true, a, b);
        });

        Map<String, Integer> sorted = new LinkedHashMap<>();

        for (String key : keys)
        {
            sorted.put(key, unsorted.get(key));
        }

        return sorted;
    }

    public static List<String> filterByFolder(Collection<String> ids, String folder)
    {
        List<String> result = new ArrayList<>();

        if (ids == null)
        {
            return result;
        }

        boolean all = folder == null || folder.isEmpty();

        for (String id : ids)
        {
            if (all || folder.equals(extractFolder(id)))
            {
                result.add(id);
            }
        }

        return result;
    }

    private ModelCatalog()
    {}
}

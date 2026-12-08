package mchorse.bbs_mod.utils.presets;

import mchorse.bbs_mod.settings.values.ui.KeyFavorites;
import mchorse.bbs_mod.settings.values.ui.ValueStringKeys;
import mchorse.bbs_mod.utils.NaturalOrderComparator;
import mchorse.bbs_mod.utils.Pair;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Pure domain helpers for preset browsing: scope-keyed favorites and breadcrumb paths.
 */
public final class PresetCatalogUtils
{
    public static String favoriteKey(String scope, String id)
    {
        if (id == null || id.isEmpty())
        {
            return "";
        }

        if (scope == null || scope.isEmpty())
        {
            return id;
        }

        return scope + ":" + id;
    }

    public static boolean isFavorite(ValueStringKeys store, String scope, String id)
    {
        return KeyFavorites.isFavorite(store, favoriteKey(scope, id));
    }

    public static boolean toggleFavorite(ValueStringKeys store, String scope, String id)
    {
        return KeyFavorites.toggle(store, favoriteKey(scope, id));
    }

    public static void removeFavorite(ValueStringKeys store, String scope, String id)
    {
        if (store == null)
        {
            return;
        }

        String key = favoriteKey(scope, id);

        if (key.isEmpty())
        {
            return;
        }

        Set<String> current = store.get();

        if (current != null && current.contains(key))
        {
            Set<String> updated = new HashSet<>(current);

            updated.remove(key);
            store.set(updated);
        }
    }

    public static void renameFavorite(ValueStringKeys store, String scope, String oldId, String newId)
    {
        if (store == null)
        {
            return;
        }

        String oldKey = favoriteKey(scope, oldId);
        String newKey = favoriteKey(scope, newId);

        if (oldKey.isEmpty() || newKey.isEmpty() || oldKey.equals(newKey))
        {
            return;
        }

        Set<String> current = store.get();

        if (current != null && current.contains(oldKey))
        {
            Set<String> updated = new HashSet<>(current);

            updated.remove(oldKey);
            updated.add(newKey);
            store.set(updated);
        }
    }

    public static List<String> filterFavorites(ValueStringKeys store, String scope, Collection<String> allIds)
    {
        List<String> result = new ArrayList<>();

        if (allIds == null)
        {
            return result;
        }

        for (String id : allIds)
        {
            if (isFavorite(store, scope, id))
            {
                result.add(id);
            }
        }

        result.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return result;
    }

    /**
     * Split a relative folder path such as {@code "a/b/c"} into pairs of
     * {@code (segmentName, cumulativeRelativePath)}.
     */
    public static List<Pair<String, String>> splitBreadcrumbs(String cwd)
    {
        List<Pair<String, String>> segments = new ArrayList<>();

        if (cwd == null || cwd.isEmpty())
        {
            return segments;
        }

        String[] parts = cwd.split("/");
        StringBuilder path = new StringBuilder();

        for (String part : parts)
        {
            if (part.isEmpty())
            {
                continue;
            }

            if (path.length() > 0)
            {
                path.append('/');
            }

            path.append(part);
            segments.add(new Pair<>(part, path.toString()));
        }

        return segments;
    }

    private PresetCatalogUtils()
    {}
}

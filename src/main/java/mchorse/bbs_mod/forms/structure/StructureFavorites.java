package mchorse.bbs_mod.forms.structure;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistent set of user-favorited structure template IDs, backed by {@link BBSSettings#favoriteStructures}.
 */
public final class StructureFavorites
{
    public static boolean isFavorite(String id)
    {
        if (id == null || id.isEmpty() || BBSSettings.favoriteStructures == null)
        {
            return false;
        }

        Set<String> current = BBSSettings.favoriteStructures.get();

        return current != null && current.contains(id);
    }

    public static boolean toggle(String id)
    {
        if (id == null || id.isEmpty() || BBSSettings.favoriteStructures == null)
        {
            return false;
        }

        Set<String> current = BBSSettings.favoriteStructures.get();
        Set<String> updated = current == null ? new HashSet<>() : new HashSet<>(current);
        boolean added;

        if (updated.contains(id))
        {
            updated.remove(id);
            added = false;
        }
        else
        {
            updated.add(id);
            added = true;
        }

        BBSSettings.favoriteStructures.set(updated);

        return added;
    }

    public static List<String> getSorted()
    {
        List<String> list = new ArrayList<>();

        if (BBSSettings.favoriteStructures == null)
        {
            return list;
        }

        Set<String> current = BBSSettings.favoriteStructures.get();

        if (current != null)
        {
            list.addAll(current);
        }

        list.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return list;
    }

    private StructureFavorites()
    {}
}

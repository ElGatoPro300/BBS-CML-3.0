package mchorse.bbs_mod.settings.values.ui;

import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared domain helper for persistent favorite sets backed by {@link ValueStringKeys}.
 */
public final class KeyFavorites
{
    public static boolean isFavorite(ValueStringKeys store, String id)
    {
        if (store == null || id == null || id.isEmpty())
        {
            return false;
        }

        Set<String> current = store.get();

        return current != null && current.contains(id);
    }

    public static boolean toggle(ValueStringKeys store, String id)
    {
        if (store == null || id == null || id.isEmpty())
        {
            return false;
        }

        Set<String> current = store.get();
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

        store.set(updated);

        return added;
    }

    public static List<String> getSorted(ValueStringKeys store)
    {
        List<String> list = new ArrayList<>();

        if (store == null)
        {
            return list;
        }

        Set<String> current = store.get();

        if (current != null)
        {
            list.addAll(current);
        }

        list.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return list;
    }

    private KeyFavorites()
    {}
}

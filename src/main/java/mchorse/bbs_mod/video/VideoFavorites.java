package mchorse.bbs_mod.video;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.utils.NaturalOrderComparator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Persistent set of user-favorited video asset IDs, backed by {@link BBSSettings#favoriteVideos}.
 */
public final class VideoFavorites
{
    public static boolean isFavorite(String id)
    {
        if (id == null || id.isEmpty() || BBSSettings.favoriteVideos == null)
        {
            return false;
        }

        Set<String> current = BBSSettings.favoriteVideos.get();

        return current != null && current.contains(id);
    }

    public static boolean toggle(String id)
    {
        if (id == null || id.isEmpty() || BBSSettings.favoriteVideos == null)
        {
            return false;
        }

        Set<String> current = BBSSettings.favoriteVideos.get();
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

        BBSSettings.favoriteVideos.set(updated);

        return added;
    }

    public static void rename(String oldId, String newId)
    {
        if (oldId == null || newId == null || !isFavorite(oldId))
        {
            return;
        }

        Set<String> updated = new HashSet<>(BBSSettings.favoriteVideos.get());

        updated.remove(oldId);
        updated.add(newId);
        BBSSettings.favoriteVideos.set(updated);
    }

    public static void remove(String id)
    {
        if (id == null || !isFavorite(id))
        {
            return;
        }

        Set<String> updated = new HashSet<>(BBSSettings.favoriteVideos.get());

        updated.remove(id);
        BBSSettings.favoriteVideos.set(updated);
    }

    public static List<String> getSorted()
    {
        List<String> list = new ArrayList<>();

        if (BBSSettings.favoriteVideos == null)
        {
            return list;
        }

        Set<String> current = BBSSettings.favoriteVideos.get();

        if (current != null)
        {
            list.addAll(current);
        }

        list.sort((a, b) -> NaturalOrderComparator.compare(true, a, b));

        return list;
    }

    private VideoFavorites()
    {}
}

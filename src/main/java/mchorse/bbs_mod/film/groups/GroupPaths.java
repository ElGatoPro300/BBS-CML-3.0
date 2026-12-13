package mchorse.bbs_mod.film.groups;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Operations on the path of groups a replay is in: the ids of its groups, outermost first, joined
 * by {@code /} (the same shape 2.2 saves). Plain strings, no game classes.
 */
public final class GroupPaths
{
    public static final String SEPARATOR = "/";

    private GroupPaths()
    {}

    /** The ids of a path, outermost first; empty for the empty path. */
    public static List<String> ids(String path)
    {
        List<String> ids = new ArrayList<>();

        if (path != null && !path.isEmpty())
        {
            for (String id : path.split(SEPARATOR))
            {
                if (!id.isEmpty())
                {
                    ids.add(id);
                }
            }
        }

        return ids;
    }

    /** The path of a group that is in {@code parentPath}: the full path its members hold. */
    public static String child(String parentPath, String id)
    {
        return parentPath == null || parentPath.isEmpty() ? id : parentPath + SEPARATOR + id;
    }

    /** The path one level up; empty at the root. */
    public static String parent(String path)
    {
        int cut = path == null ? -1 : path.lastIndexOf(SEPARATOR);

        return cut < 0 ? "" : path.substring(0, cut);
    }

    /** The id of the innermost group, or an empty string. */
    public static String last(String path)
    {
        int cut = path == null ? -1 : path.lastIndexOf(SEPARATOR);

        return path == null ? "" : cut < 0 ? path : path.substring(cut + 1);
    }

    /** How many groups deep the path is. */
    public static int depth(String path)
    {
        return ids(path).size();
    }

    /** Whether the path goes through the group with this id. */
    public static boolean contains(String path, String id)
    {
        return !id.isEmpty() && ids(path).contains(id);
    }

    /** Whether {@code path} is {@code ancestor} or a path below it. */
    public static boolean isWithin(String path, String ancestor)
    {
        if (ancestor == null || ancestor.isEmpty())
        {
            return true;
        }

        return path != null && (path.equals(ancestor) || path.startsWith(ancestor + SEPARATOR));
    }

    /** Moves everything under {@code oldRoot} to {@code newRoot}; other paths are returned as they are. */
    public static String reparent(String path, String oldRoot, String newRoot)
    {
        if (!isWithin(path, oldRoot) || oldRoot.isEmpty() && newRoot.isEmpty())
        {
            return path;
        }

        String rest = oldRoot.isEmpty() ? path : path.substring(oldRoot.length());

        if (!rest.isEmpty() && rest.startsWith(SEPARATOR))
        {
            rest = rest.substring(SEPARATOR.length());
        }

        return rest.isEmpty() ? newRoot : child(newRoot, rest);
    }

    /** Replaces the ids of a path (for a copy of a group: every group gets a new id). */
    public static String remap(String path, Map<String, String> newIds)
    {
        List<String> ids = ids(path);

        for (int i = 0; i < ids.size(); i++)
        {
            ids.set(i, newIds.getOrDefault(ids.get(i), ids.get(i)));
        }

        return String.join(SEPARATOR, ids);
    }

    /** The path without the given group (its members go up one level). */
    public static String without(String path, String id)
    {
        List<String> ids = ids(path);

        ids.remove(id);

        return String.join(SEPARATOR, ids);
    }
}

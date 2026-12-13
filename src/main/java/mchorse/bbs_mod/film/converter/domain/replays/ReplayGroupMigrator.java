package mchorse.bbs_mod.film.converter.domain.replays;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.groups.GroupPaths;

import java.util.HashSet;
import java.util.Set;

/**
 * The groups of the replays of a 2.2 film, as 3.0 reads them. 2.2 gives every replay a
 * {@code uuid} and puts in {@code group} the path of the group uuids a replay is in
 * ({@code is_group} replays are the groups): 3.0 keeps the path and calls the id {@code uid}.
 * The oldest data had a plain folder name in {@code group}: that becomes the category of the
 * replay, the single-level folder 3.0 has for it. A path that leads to no group is dropped.
 */
public final class ReplayGroupMigrator
{
    private static final String UUID_KEY = "uuid";
    private static final String UID_KEY = "uid";

    private ReplayGroupMigrator()
    {}

    /** Migrates the replays of a film in place; they have already gone through {@link ReplayMigrator}. */
    public static void apply(ListType replays)
    {
        Set<String> groups = new HashSet<>();

        for (int i = 0; i < replays.size(); i++)
        {
            if (replays.get(i) instanceof MapType replay)
            {
                String uuid = replay.getString(UUID_KEY, "");

                if (!uuid.isEmpty() && !replay.has(UID_KEY))
                {
                    replay.putString(UID_KEY, uuid);
                }

                replay.remove(UUID_KEY);

                if (replay.getBool("is_group") && !uuid.isEmpty())
                {
                    groups.add(uuid);
                }
            }
        }

        for (int i = 0; i < replays.size(); i++)
        {
            if (replays.get(i) instanceof MapType replay && replay.has("group"))
            {
                migratePath(replay, groups);
            }
        }
    }

    private static void migratePath(MapType replay, Set<String> groups)
    {
        String path = replay.getString("group", "");
        boolean known = !path.isEmpty();

        for (String id : GroupPaths.ids(path))
        {
            known &= groups.contains(id);
        }

        if (path.isEmpty() || known)
        {
            return;
        }

        replay.remove("group");

        /* A uuid that was never a group of the film is a leftover; a name is a folder */
        if (!looksLikeUuid(path) && !replay.has("category"))
        {
            replay.putString("category", path.replace(GroupPaths.SEPARATOR, " "));
        }
    }

    private static boolean looksLikeUuid(String path)
    {
        for (String id : GroupPaths.ids(path))
        {
            if (id.length() != 36 || id.indexOf('-') < 0)
            {
                return false;
            }
        }

        return true;
    }
}

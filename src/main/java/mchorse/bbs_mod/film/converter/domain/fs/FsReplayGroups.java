package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.groups.GroupPaths;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The folders of the replay list. In BBS FS a replay holds the path of its folder ({@code Crowd/Guards}); in 3.0 a folder is a
 * replay of its own and the ones inside hold the ids of the path. Each group goes right before the first replay it holds.
 */
public final class FsReplayGroups
{
    private final ListType arranged = new ListType();
    private final int[] positions;
    /** Path of a folder to the path of ids its members hold. */
    private final Map<String, String> groups = new LinkedHashMap<>();

    /**
     * @param replays the replays to arrange; the folder of each one is replaced by its groups
     * @param folders the folders that exist, also the empty ones
     */
    public FsReplayGroups(ListType replays, ListType folders)
    {
        this.positions = new int[replays.size()];

        for (int i = 0; i < replays.size(); i++)
        {
            if (replays.get(i) instanceof MapType replay)
            {
                String group = this.group(replay.getString("category"));

                replay.remove("category");

                if (!group.isEmpty())
                {
                    replay.putString("group", group);
                }
            }

            this.positions[i] = this.arranged.size();
            this.arranged.add(replays.get(i));
        }

        for (BaseType folder : folders)
        {
            this.group(folder.isString() ? folder.asString() : "");
        }
    }

    public ListType getReplays()
    {
        return this.arranged;
    }

    /** Where each replay ended up. */
    public int[] getPositions()
    {
        return this.positions;
    }

    /** The path of ids of a folder, whose groups are made when they are missing. */
    private String group(String folder)
    {
        String path = "";
        String ids = "";

        for (String segment : folder.split("/"))
        {
            String name = segment.trim();

            if (name.isEmpty())
            {
                continue;
            }

            path = path.isEmpty() ? name : path + "/" + name;

            String existing = this.groups.get(path);

            if (existing == null)
            {
                /* The id comes from the path, so converting a film twice gives the same groups */
                String uid = UUID.nameUUIDFromBytes(("bbs-fs-folder:" + path).getBytes(StandardCharsets.UTF_8)).toString();
                MapType group = new MapType();

                group.putString("uid", uid);
                group.putBool("is_group", true);
                group.putString("label", name);

                if (!ids.isEmpty())
                {
                    group.putString("group", ids);
                }

                existing = GroupPaths.child(ids, uid);
                this.groups.put(path, existing);
                this.arranged.add(group);
            }

            ids = existing;
        }

        return ids;
    }
}

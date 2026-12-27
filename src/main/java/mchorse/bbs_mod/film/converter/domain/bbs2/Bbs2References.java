package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.fs.FsReplayGroups;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.ArrayList;
import java.util.Map;

/**
 * The folders of the replay list become replays of their own in 3.0, which moves the ones below. Both mods address a replay by its
 * place in the list, so the anchors and the camera clips have to follow.
 */
public final class Bbs2References
{
    private static final String ACTOR = "actor";
    private static final String SELECTOR = "selector";

    private final int[] positions;
    private final MigrationContext context;

    /** Puts the replays in the groups of 3.0 and updates what points at them. */
    public static FsReplayGroups arrange(MapType film, MigrationContext context)
    {
        ListType replays = film.getList("replays");
        ListType folders = new ListType();

        for (BaseType entry : replays)
        {
            if (entry instanceof MapType replay)
            {
                replay.putString("category", folder(replay.getString("category")));
            }
        }

        for (BaseType entry : film.getList("replay_categories"))
        {
            folders.addString(entry.isString() ? folder(entry.asString()) : "");
        }

        FsReplayGroups groups = new FsReplayGroups(replays, folders);
        Bbs2References references = new Bbs2References(groups.getPositions(), context);

        for (int i = 0; i < replays.size(); i++)
        {
            context.path("$.replays[" + i + "]");
            references.anchors(replays.get(i));
        }

        ListType camera = film.getList("camera");

        for (int i = 0; i < camera.size(); i++)
        {
            context.path("$.camera[" + i + "]");

            if (camera.get(i) instanceof MapType clip && clip.has(SELECTOR))
            {
                clip.putInt(SELECTOR, references.position((int) Bbs2Values.number(Bbs2Values.first(clip.get(SELECTOR)), -1D), SELECTOR));
            }
        }

        context.path("$");

        return groups;
    }

    /** BBS 2 has one level of folders. */
    private static String folder(String path)
    {
        int slash = path.indexOf('/');

        return (slash < 0 ? path : path.substring(0, slash)).trim();
    }

    private Bbs2References(int[] positions, MigrationContext context)
    {
        this.positions = positions;
        this.context = context;
    }

    private int position(int index, String field)
    {
        if (index < 0)
        {
            return index;
        }

        if (index >= this.positions.length)
        {
            this.context.issue("missing_target", field + "." + index);

            return -1;
        }

        return this.positions[index];
    }

    /** Anchors are in the replay, in its forms and in their tracks. */
    private void anchors(BaseType data)
    {
        if (data instanceof ListType list)
        {
            list.forEach(this::anchors);
        }
        else if (data instanceof MapType map)
        {
            if (map.has("attachment") && map.get(ACTOR) != null && map.get(ACTOR).isNumeric())
            {
                map.put(ACTOR, new IntType(this.position(map.getInt(ACTOR), "anchor")));
            }

            for (Map.Entry<String, BaseType> entry : new ArrayList<>(map.elements.entrySet()))
            {
                this.anchors(entry.getValue());
            }
        }
    }
}

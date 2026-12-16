package mchorse.bbs_mod.collab.film;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The replays of the mobs that a take captured, carried with the replay of the player when the take ends.
 *
 * <p>The server gets a mob only as it was when it was captured (a keyframe at the tick of the capture), and the film that it answers
 * the editor with replaces the one of the editor, so what the take recorded for the mobs has to reach it with the take.
 * The clips of these replays point at other replays of the film by their id (the position in the list), never at an entity of the
 * world, so keeping the ids in step with the positions is all that they need.</p>
 */
public final class RecordingMobs
{
    /** The key of the list of captured replays in the data of a finished take. */
    public static final String KEY = "captured_replays";

    private static final String INDEX = "index";
    private static final String DATA = "data";

    private RecordingMobs()
    {}

    /**
     * The captured replays of the film and the group folders they are in (the take made those too), each with the position
     * it has in it, the first in the list first.
     */
    public static ListType pack(Film film, Replay target, List<Replay> captured)
    {
        List<Replay> list = new ArrayList<>(captured);

        addGroups(film, list);
        list.sort(Comparator.comparingInt((replay) -> film.replays.getList().indexOf(replay)));

        ListType packed = new ListType();

        for (Replay replay : list)
        {
            int index = film.replays.getList().indexOf(replay);

            if (replay == target || index < 0)
            {
                continue;
            }

            replay.ensureUid();

            MapType entry = new MapType();

            entry.putInt(INDEX, index);
            entry.put(DATA, replay.toData());
            packed.add(entry);
        }

        return packed;
    }

    /** Adds the groups of the replays of the list, and the groups those are in. */
    private static void addGroups(Film film, List<Replay> list)
    {
        for (int i = 0; i < list.size(); i++)
        {
            String group = list.get(i).group.get();

            if (group.isEmpty())
            {
                continue;
            }

            for (Replay replay : film.replays.getList())
            {
                if (replay.uid.get().equals(group) && !list.contains(replay))
                {
                    list.add(replay);
                }
            }
        }
    }

    /**
     * Puts the captured replays in the film: the one that the film has already (by its uid, else by the position when it has none) is
     * made as the take left it, and the one that it has not is added at the end, where a replay captured later is.
     *
     * @param targetIndex the position of the replay of the player, that the take merged on its own
     */
    public static void merge(Film film, BaseType packed, int targetIndex)
    {
        if (packed == null || !packed.isList())
        {
            return;
        }

        ListType list = packed.asList();

        for (int i = 0; i < list.size(); i++)
        {
            if (!list.get(i).isMap() || !list.get(i).asMap().has(DATA, BaseType.TYPE_MAP))
            {
                continue;
            }

            MapType entry = list.get(i).asMap();
            MapType data = entry.getMap(DATA);
            List<String> uids = new ArrayList<>();

            for (Replay replay : film.replays.getList())
            {
                uids.add(replay.uid.get());
            }

            int at = RecordingTakes.resolve(uids, entry.getInt(INDEX, -1), data.getString("uid", ""));

            if (at == targetIndex && at >= 0)
            {
                continue;
            }

            if (at >= 0)
            {
                film.replays.getList().get(at).fromData(data);

                continue;
            }

            film.replays.addReplay().fromData(data);
        }
    }
}

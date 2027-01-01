package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.groups.GroupPaths;
import mchorse.bbs_mod.utils.CollectionUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Copies of some replays that are made together. What one of them has in another one (what its constraints follow, what its ropes are tied to, what it is
 * anchored to) is, in the copies, in the copy of that one. What is in a replay that was not copied stays there.
 */
public final class ReplayCopies
{
    /** Where the clipboard keeps the places of the replays. */
    public static final String PLACES = "places";
    private static final String UID = "uid";

    private final List<MapType> data;
    /** The new ids of the ones that needed another one. */
    private final Map<String, String> ids = new HashMap<>();
    /** The places that the replays had in their film, when they are known. */
    private final List<Integer> places;
    private final int first;

    /**
     * @param replays the data of the replays
     * @param places  where each one was in the film it was copied from; empty when it is not known
     * @param film    where the copies go, at the end
     */
    public ReplayCopies(List<? extends BaseType> replays, List<Integer> places, List<Replay> film)
    {
        Set<String> taken = new HashSet<>();

        film.forEach((replay) -> taken.add(replay.uid.get()));
        this.places = places.size() == replays.size() ? List.copyOf(places) : List.of();
        this.first = film.size();
        this.data = relink(replays, taken, this.ids);
    }

    /**
     * @param taken the ids that are in the film already
     * @param ids   gets the new ids, by the ones they replace
     * @return copies of the data, which is not changed
     */
    public static List<MapType> relink(List<? extends BaseType> replays, Set<String> taken, Map<String, String> ids)
    {
        Set<String> used = new HashSet<>(taken);
        List<MapType> copies = new ArrayList<>();

        for (BaseType replay : replays)
        {
            String uid = replay instanceof MapType map ? map.getString(UID) : "";

            /* One that was cut and is put back is still the same for the ones that stayed */
            if (!uid.isEmpty() && !used.add(uid))
            {
                ids.put(uid, UUID.randomUUID().toString());
            }
        }

        for (BaseType replay : replays)
        {
            copies.add(replay instanceof MapType map ? (MapType) relink(map, ids) : new MapType());
        }

        return copies;
    }

    /** The places of some replays in their film. Two of them can have the same data. */
    public static List<Integer> getPlaces(List<Replay> replays, List<Replay> film)
    {
        return replays.stream().map((replay) -> CollectionUtils.getIndex(film, replay)).toList();
    }

    /** The same, to put them in the clipboard. */
    public static ListType writePlaces(List<Replay> replays, List<Replay> film)
    {
        ListType places = new ListType();

        getPlaces(replays, film).forEach(places::addInt);

        return places;
    }

    public static List<Integer> readPlaces(MapType clipboard)
    {
        List<Integer> places = new ArrayList<>();

        clipboard.getList(PLACES).forEach((place) -> places.add(place.isNumeric() ? place.asNumeric().intValue() : -1));

        return places;
    }

    private static BaseType relink(BaseType value, Map<String, String> ids)
    {
        if (value instanceof MapType map)
        {
            MapType copy = new MapType();

            for (String key : map.keys())
            {
                copy.put(key, relink(map.get(key), ids));
            }

            return copy;
        }

        if (value instanceof ListType list)
        {
            ListType copy = new ListType();

            list.forEach((element) -> copy.add(relink(element, ids)));

            return copy;
        }

        /* An id is made at random: nothing else is the same */
        String id = value.isString() ? ids.get(value.asString()) : null;

        return id == null ? value.copy() : new StringType(id);
    }

    public int size()
    {
        return this.data.size();
    }

    /** Makes a replay that was just added to the film one of the copies. They have to be added in their order. */
    public void read(int index, Replay replay)
    {
        replay.fromData(this.data.get(index));
        replay.stableId.set("");
        replay.group.set(GroupPaths.remap(replay.group.get(), this.ids));

        if (!this.places.isEmpty())
        {
            /* An anchor knows the replay by its place */
            ReplayReferences.remap(replay, (place) ->
            {
                int copy = place < 0 ? -1 : this.places.indexOf(place);

                return copy < 0 ? place : this.first + copy;
            });
        }
    }
}

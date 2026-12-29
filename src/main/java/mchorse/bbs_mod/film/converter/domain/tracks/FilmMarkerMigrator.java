package mchorse.bbs_mod.film.converter.domain.tracks;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.markers.FilmMarker;

/** Turns the markers of BBS FS and BBS 2, which only name their text differently, into the ones of 3.0. */
public final class FilmMarkerMigrator
{
    private static final String MARKERS = "markers";

    private FilmMarkerMigrator()
    {}

    /** @param nameKey the field that has the text of a marker */
    public static void migrate(MapType film, String nameKey)
    {
        ListType source = film.getList(MARKERS);
        ListType markers = new ListType();

        film.remove(MARKERS);

        for (int i = 0; i < source.size(); i++)
        {
            if (!(source.get(i) instanceof MapType marker))
            {
                continue;
            }

            MapType migrated = new MapType();

            migrated.putInt("tick", Math.max(0, marker.getInt("tick")));
            migrated.putString("name", marker.getString(nameKey));
            migrated.putInt("color", marker.getInt("color", FilmMarker.DEFAULT_COLOR) & 0xffffff);
            markers.add(migrated);
        }

        if (!markers.isEmpty())
        {
            film.put(MARKERS, markers);
        }
    }
}

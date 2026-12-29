package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FilmMarkerMigrator;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;

/**
 * Turns a film of BBS FS into one of 3.0. Pure mapping of data: reading, backups and the report belong to the caller. What has
 * no place in 3.0 is left out and reported, never dropped in silence.
 */
public final class FsFilmConverter
{
    /** The last format of BBS FS this was written for. */
    public static final int KNOWN_VERSION = 2;

    private static final String VERSION = "bbs_version";

    private final ImageSizes sizes;

    /** The version of the format the film was saved in; 0 for the films from before it was written. */
    public static int version(MapType film)
    {
        return film.getInt(VERSION);
    }

    /** @param sizes how to know the size of the images of the film */
    public FsFilmConverter(ImageSizes sizes)
    {
        this.sizes = sizes;
    }

    /** @param source the film, which is not changed */
    public MapType convert(MapType source, MigrationContext context)
    {
        MapType film = source.copy().asMap();
        int version = version(source);

        context.sourceFormat("FS " + version);
        context.path("$");

        if (version > KNOWN_VERSION)
        {
            context.issue("approximation", VERSION + "." + version);
        }

        film.remove(VERSION);
        FilmMarkerMigrator.migrate(film, "title");
        FsFields.drop(film, "mob_recording_radius", 0F, context);

        FsReplayGroups groups = new FsReplayGroups(film.getList("replays"), film.getList("replay_categories"));
        ListType originals = source.getList("replays");
        FsReferences references = new FsReferences(originals, groups.getPositions());

        for (int i = 0; i < originals.size(); i++)
        {
            context.path("$.replays[" + i + "]");

            if (groups.getReplays().get(groups.getPositions()[i]) instanceof MapType replay)
            {
                FsReplayMigrator.migrate(replay, originals.getMap(i), references, context);
            }
            else
            {
                context.issue("invalid_entry", "replay");
            }
        }

        film.put("replays", groups.getReplays());
        film.put("replay_categories", new ListType());
        film.put("camera", FsCameraMigrator.migrate(film.getList("camera"), references, this.sizes, context));

        if (!film.has("time_spent_active"))
        {
            film.putLong("time_spent_active", 0L);
        }

        context.path("$");

        return film;
    }
}

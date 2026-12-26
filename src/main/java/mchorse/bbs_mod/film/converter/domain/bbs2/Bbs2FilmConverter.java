package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;

/**
 * Turns a film of BBS 2 (mod 2.6, format 1-3) into one of 3.0. Pure mapping of data: reading, backups and the report belong to
 * the caller. Nothing is mutated in the input and nothing is dropped silently.
 */
public final class Bbs2FilmConverter
{
    /** The last format of BBS 2 this converter was written for. */
    public static final int KNOWN_VERSION = 3;

    private static final String VERSION = "bbs_format";

    private final ImageSizes sizes;

    /** The format version the film was saved in; 0 when absent. */
    public static int version(MapType film)
    {
        return film.getInt(VERSION);
    }

    public Bbs2FilmConverter()
    {
        this(ImageSizes.UNKNOWN);
    }

    public Bbs2FilmConverter(ImageSizes sizes)
    {
        this.sizes = sizes == null ? ImageSizes.UNKNOWN : sizes;
    }

    /** @param source the film, which is not changed */
    public MapType convert(MapType source, MigrationContext context)
    {
        MapType film = source.copy().asMap();
        int version = version(source);

        context.sourceFormat("BBS 2 " + version);
        context.path("$");

        if (version > KNOWN_VERSION)
        {
            context.issue("approximation", VERSION + "." + version);
        }

        film.remove(VERSION);
        FsFields.drop(film, "markers", "", context);
        FsFields.drop(film, "mob_recording_radius", 0F, context);

        ListType replays = film.getList("replays");
        ListType originals = source.getList("replays");
        ListType sourceCamera = source.getList("camera");

        for (int i = 0; i < replays.size(); i++)
        {
            context.path("$.replays[" + i + "]");

            if (replays.get(i) instanceof MapType replay && originals.get(i) instanceof MapType original)
            {
                Bbs2ReplayMigrator.migrate(replay, original, sourceCamera, context);
            }
            else
            {
                context.issue("invalid_entry", "replay");
            }
        }

        film.put("camera", Bbs2CameraMigrator.migrate(film.getList("camera"), this.sizes, context));

        context.path("$");
        Bbs2RelativeCoordinates.apply(film, context);

        if (!film.has("time_spent_active"))
        {
            film.putLong("time_spent_active", 0L);
        }

        return film;
    }
}

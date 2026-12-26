package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsFields;

import java.util.Map;
import java.util.Set;

/**
 * Turns a film of BBS 2 (mod 2.6, format 1-3) into one of 3.0. Pure mapping of data: reading, backups and the report belong to
 * the caller. Nothing is mutated in the input and nothing is dropped silently.
 */
public final class Bbs2FilmConverter
{
    /** The last format of BBS 2 this converter was written for. */
    public static final int KNOWN_VERSION = 3;

    private static final String VERSION = "bbs_format";
    private static final Set<String> DEFERRED_CAMERA_CLIPS = Set.of("bbs:movement", "movement", "bbs:filter", "filter");

    /** The format version the film was saved in; 0 when absent. */
    public static int version(MapType film)
    {
        return film.getInt(VERSION);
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

        /* B2 applies relative_coordinates to world positions; report it in B1 when non-zero. */
        if (film.has("relative_coordinates"))
        {
            if (hasNonZeroCoordinates(film.get("relative_coordinates")))
            {
                context.issue("unsupported_type", "relative_coordinates");
            }

            film.remove("relative_coordinates");
        }

        ListType replays = film.getList("replays");
        ListType originals = source.getList("replays");

        for (int i = 0; i < replays.size(); i++)
        {
            context.path("$.replays[" + i + "]");

            if (replays.get(i) instanceof MapType replay && originals.get(i) instanceof MapType original)
            {
                Bbs2ReplayMigrator.migrate(replay, original, context);
            }
            else
            {
                context.issue("invalid_entry", "replay");
            }
        }

        film.put("camera", migrateCameraStub(film.getList("camera"), context));

        if (!film.has("time_spent_active"))
        {
            film.putLong("time_spent_active", 0L);
        }

        context.path("$");

        return film;
    }

    /** B2/B5 migrate camera clips; in B1, report BBS 2-only or animated clips so nothing is dropped silently. */
    private static ListType migrateCameraStub(ListType clips, MigrationContext context)
    {
        ListType result = new ListType();

        for (int i = 0; i < clips.size(); i++)
        {
            context.path("$.camera[" + i + "]");

            if (!(clips.get(i) instanceof MapType clip))
            {
                context.issue("invalid_entry", "clip");

                continue;
            }

            String type = clip.getString("type");

            if (DEFERRED_CAMERA_CLIPS.contains(type) || containsAnimatedField(clip))
            {
                context.issue("unsupported_type", type.isEmpty() ? "camera_clip" : type);

                continue;
            }

            result.add(clip);
            context.addCameraClip();
        }

        return result;
    }

    private static boolean containsAnimatedField(BaseType data)
    {
        if (Bbs2Values.isAnimated(data))
        {
            return true;
        }

        if (data instanceof MapType map)
        {
            for (Map.Entry<String, BaseType> entry : map)
            {
                if (containsAnimatedField(entry.getValue()))
                {
                    return true;
                }
            }
        }
        else if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (containsAnimatedField(entry))
                {
                    return true;
                }
            }
        }

        return false;
    }

    private static boolean hasNonZeroCoordinates(BaseType data)
    {
        if (data instanceof MapType map)
        {
            return map.getDouble("x") != 0D || map.getDouble("y") != 0D || map.getDouble("z") != 0D;
        }

        if (data instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry.isNumeric() && entry.asNumeric().doubleValue() != 0D)
                {
                    return true;
                }
            }
        }

        return false;
    }
}

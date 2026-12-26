package mchorse.bbs_mod.film.converter.domain.fs;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.utils.interps.Interpolations;

import java.util.Set;

/** The tracks of BBS FS as the map of keys of 3.0, with the body parts by position. */
public final class FsTrackFlattener
{
    private static final String BONES = "pose.bones.";

    /** Properties a form has in BBS FS and not in 3.0. */
    private static final Set<String> UNSUPPORTED = Set.of(
        "color_overlay", "cem_sitting", "cem_tamed", "cem_aggressive", "cem_on_shoulder", "cem_burning", "cem_in_lava",
        "cem_climbing", "cem_crawling", "cem_health"
    );

    private FsTrackFlattener()
    {}

    /**
     * @param root the form the tracks belong to, as it was before the conversion
     */
    public static MapType flatten(MapType properties, MapType root, FsReferences references, MigrationContext context)
    {
        MapType result = new MapType();
        String path = context.getPath();

        for (FsTrack track : FsTrackReader.read(properties, context))
        {
            context.path(path + "." + track.describe());

            String form = FsReferences.formPath(root, track.form());
            String key = key(track);

            if (form == null)
            {
                context.issue("missing_target", track.form());
            }
            else if (key == null)
            {
                context.issue("unsupported_type", track.describe());
            }
            else
            {
                put(result, form.isEmpty() ? key : form + "/" + key, track.channel(), context);
            }
        }

        context.path(path);

        return result;
    }

    private static String key(FsTrack track)
    {
        return switch (track.kind())
        {
            case FsTrack.PROPERTY -> UNSUPPORTED.contains(track.subject()) ? null : track.subject();
            case FsTrack.BONE -> BONES + track.subject();
            default -> null;
        };
    }

    private static void put(MapType result, String key, MapType channel, MigrationContext context)
    {
        if (result.has(key))
        {
            context.issue("channel_collision", key);

            return;
        }

        MapType copy = channel.copy().asMap();

        interpolations(copy, context);
        result.put(key, copy);
    }

    /** Leaves in a channel only the interpolations 3.0 has. */
    public static void interpolations(MapType channel, MigrationContext context)
    {
        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key && key.has("interp") && !Interpolations.MAP.containsKey(InterpolationMigration.id(key.get("interp"))))
            {
                key.put("interp", InterpolationMigration.normalize(key.get("interp"), context));
            }
        }
    }
}

package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.SurfaceEffectsMigrator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.replays.PoseToLimbsMigrator;

/** A keyframe preset: a map from the id of each track to its type and keys. */
public final class KeyframePresetMigrator
{
    private KeyframePresetMigrator()
    {}

    public static MapType convert(MapType preset, MigrationContext context)
    {
        MapType source = preset.copy().asMap();

        InterpolationMigration.visit(source, "$", context);

        MapType result = new MapType();

        for (String id : source.keys())
        {
            context.path("$." + id);

            /* Version 3 combines these with the form they are on, which a preset does not have */
            if (SurfaceEffectsMigrator.FIELDS.contains(id.substring(id.lastIndexOf('/') + 1)))
            {
                context.issue("archived_field", "track." + id);
                continue;
            }

            String key = PoseToLimbsMigrator.normalizeChannelKey(id);

            /* A track that already has the new id wins over the one renamed to it */
            if (!key.equals(id) && (source.has(key) || result.has(key)))
            {
                context.issue("channel_collision", key);
                continue;
            }

            BaseType track = source.get(id);

            if (track instanceof MapType channel)
            {
                values(channel, context);
            }

            result.put(key, track);
        }

        context.path("$");
        SecondaryRotationMigration.apply(result, context);

        return result;
    }

    private static void values(MapType channel, MigrationContext context)
    {
        String type = channel.getString("type");

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType key && key.get("value") instanceof MapType value)
            {
                if (type.equals("pose"))
                {
                    PoseTransformMigrator.pose(value, context);
                }
                else if (type.equals("pose_transform"))
                {
                    PoseTransformMigrator.migrate(value, context);
                }
            }
        }
    }
}

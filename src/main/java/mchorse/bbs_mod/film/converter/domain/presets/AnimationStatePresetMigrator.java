package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2TrackMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.AnchorMigrator;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.InterpolationMigration;
import mchorse.bbs_mod.film.converter.domain.replays.PoseToLimbsMigrator;

/**
 * An animation state preset: the state, with its tracks under {@code properties}. Its paint and glow tracks stay as they are:
 * combining them needs the form, which a preset does not have.
 */
public final class AnimationStatePresetMigrator
{
    private AnimationStatePresetMigrator()
    {}

    public static MapType convert(MapType preset, MigrationContext context)
    {
        MapType result = preset.copy().asMap();

        InterpolationMigration.visit(result, "$", context);

        if (result.get("properties") instanceof MapType tracks)
        {
            MapType properties = PoseToLimbsMigrator.migrateFormProperties(tracks, context);

            AnchorMigrator.tracks(properties, context);

            for (String key : properties.keys())
            {
                if (properties.get(key) instanceof MapType channel)
                {
                    PoseTransformMigrator.track(channel, context);
                }
            }

            context.path("$");
            Cml2TrackMigrator.migrate(properties, null, "", null, context);
            result.put("properties", properties);
        }

        context.path("$");
        SecondaryRotationMigration.apply(result, context);

        return result;
    }
}

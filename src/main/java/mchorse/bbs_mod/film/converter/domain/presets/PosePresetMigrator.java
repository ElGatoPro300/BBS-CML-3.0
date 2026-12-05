package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

/** The pose presets of a model ({@code poses.json}): a map from the name of each preset to its pose. */
public final class PosePresetMigrator
{
    private PosePresetMigrator()
    {}

    public static MapType convert(MapType presets, MigrationContext context)
    {
        MapType result = presets.copy().asMap();

        for (String name : result.keys())
        {
            if (result.get(name) instanceof MapType pose)
            {
                context.path("$." + name);
                PoseTransformMigrator.pose(pose, context);
            }
        }

        context.path("$");
        SecondaryRotationMigration.apply(result, context);

        return result;
    }
}

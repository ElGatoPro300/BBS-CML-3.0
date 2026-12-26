package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2FormMigrator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

/** A body part preset: one part, or several under {@code body_parts}. */
public final class BodyPartPresetMigrator
{
    private BodyPartPresetMigrator()
    {}

    public static MapType convert(MapType preset, MigrationContext context)
    {
        MapType result = preset.copy().asMap();

        if (result.has("body_parts"))
        {
            for (BaseType data : result.getList("body_parts"))
            {
                if (data instanceof MapType part)
                {
                    part(part, context);
                }
            }
        }
        else
        {
            part(result, context);
        }

        context.path("$");
        SecondaryRotationMigration.apply(result, context);

        return result;
    }

    private static void part(MapType part, MigrationContext context)
    {
        if (part.get("form") instanceof MapType form)
        {
            part.put("form", Cml2FormMigrator.convert(form, context));
        }
    }
}

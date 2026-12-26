package mchorse.bbs_mod.film.converter.domain.presets;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2FormMigrator;
import mchorse.bbs_mod.film.converter.domain.math.SecondaryRotationMigration;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;

/** A gun preset: the properties of a gun, whose forms are the part that changed format. */
public final class GunPresetMigrator
{
    static final List<String> FORMS = List.of("form", "formThirdPerson", "formInventory", "formFirstPerson", "projectileForm", "impactForm", "zoomForm");
    /** What CML 2 saves and version 3 does not read. */
    static final List<String> UNREAD = List.of("chroma_sky", "form_lighting", "hardness", "hitbox", "light_level", "local_lighting", "name");

    private GunPresetMigrator()
    {}

    public static MapType convert(MapType preset, MigrationContext context)
    {
        MapType result = preset.copy().asMap();

        for (String key : FORMS)
        {
            if (result.get(key) instanceof MapType form && !form.getString("id").isEmpty())
            {
                context.path("$." + key);
                result.put(key, Cml2FormMigrator.convert(form, context));
            }
        }

        context.path("$");

        for (String key : UNREAD)
        {
            if (result.has(key))
            {
                context.issue("archived_field", "gun." + key);
                /* Left there, a converted preset would still be told as one of CML 2 */
                result.remove(key);
            }
        }

        SecondaryRotationMigration.apply(result, context);

        return result;
    }
}

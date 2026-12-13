package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.MathUtils;

/**
 * 2.2 saves the light of a form as a brightness (0 natural, 1 full bright) and marks it with {@code lighting_v2};
 * 3.0 keeps the old meaning (1 natural, 0 full bright), so both the form value and the tracks are turned around.
 */
public final class LightingMigrator
{
    private static final String V2 = "lighting_v2";

    private LightingMigrator()
    {}

    /** The form value; films saved without the marker (or in the compatible mode) already use the 3.0 meaning. */
    public static void form(MapType form, MigrationContext context)
    {
        if (!form.has(V2))
        {
            return;
        }

        if (form.getBool(V2) && form.get("lighting") != null && form.get("lighting").isNumeric())
        {
            form.putFloat("lighting", legacy(form.getFloat("lighting")));
        }

        form.remove(V2);
    }

    /** The tracks that 2.2 saves as brightness or lighting settings become plain floats with the 3.0 meaning. */
    public static void tracks(MapType properties, MigrationContext context)
    {
        for (String key : properties.keys())
        {
            if (!(key.equals("lighting") || key.endsWith("/lighting")) || !(properties.get(key) instanceof MapType channel))
            {
                continue;
            }

            String type = channel.getString("type", "");

            if (!type.equals("lighting_brightness") && !type.equals("lighting_settings"))
            {
                continue;
            }

            if (channel.get("keyframes") instanceof ListType keyframes)
            {
                for (BaseType element : keyframes)
                {
                    if (element instanceof MapType keyframe)
                    {
                        keyframe.putFloat("value", convert(keyframe.get("value"), key, context));
                    }
                }
            }

            channel.putString("type", "float");
        }
    }

    private static float convert(BaseType value, String key, MigrationContext context)
    {
        if (value instanceof MapType settings)
        {
            if (settings.getBool("fixed"))
            {
                /* The fixed light level has no counterpart: its share of the full light is used */
                context.issue("approximation", key + ".fixed_level");

                return legacy(MathUtils.clamp(settings.getFloat("level", 15F), 0F, 15F) / 15F);
            }

            return legacy(settings.getFloat("brightness"));
        }

        return legacy(value != null && value.isNumeric() ? value.asNumeric().floatValue() : 0F);
    }

    private static float legacy(float brightness)
    {
        return 1F - MathUtils.clamp(brightness, 0F, 1F);
    }
}

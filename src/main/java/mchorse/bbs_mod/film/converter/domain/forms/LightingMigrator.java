package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.ArrayList;
import java.util.function.Function;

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

    /**
     * The tracks that 2.2 saves as brightness or lighting settings become plain float tracks with the 3.0 meaning; the
     * fixed light level, its value and its whole levels switch of the settings become the form tracks of 3.0.
     */
    public static void tracks(MapType properties, MigrationContext context)
    {
        for (String key : new ArrayList<>(properties.keys()))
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
                String prefix = key.substring(0, key.length() - "lighting".length());

                if (type.equals("lighting_settings"))
                {
                    addFixedTracks(properties, prefix, keyframes, context);
                }

                for (BaseType element : keyframes)
                {
                    if (element instanceof MapType keyframe)
                    {
                        keyframe.putFloat("value", brightnessOf(keyframe.get("value")));
                    }
                }
            }

            channel.putString("type", "float");
        }
    }

    /** Adds the tracks of the fixed mode when any keyframe uses it; the keys keep the timing of the settings. */
    private static void addFixedTracks(MapType properties, String prefix, ListType keyframes, MigrationContext context)
    {
        boolean any = false;

        for (BaseType element : keyframes)
        {
            if (element instanceof MapType keyframe && keyframe.get("value") instanceof MapType settings && settings.getBool("fixed"))
            {
                any = true;
            }
        }

        if (!any)
        {
            return;
        }

        if (properties.has(prefix + "light_fixed") || properties.has(prefix + "light_level") || properties.has(prefix + "light_truncate"))
        {
            context.issue("channel_collision", prefix + "light_fixed");

            return;
        }

        properties.put(prefix + "light_fixed", settingsChannel("boolean", keyframes, (settings) -> settings.getBool("fixed")));
        properties.put(prefix + "light_level", settingsChannel("float", keyframes, (settings) -> settings.getFloat("level", 15F)));
        properties.put(prefix + "light_truncate", settingsChannel("boolean", keyframes, (settings) -> settings.getBool("truncate")));
    }

    private static MapType settingsChannel(String type, ListType source, Function<MapType, Object> value)
    {
        ListType keys = new ListType();

        for (BaseType element : source)
        {
            if (!(element instanceof MapType keyframe))
            {
                continue;
            }

            MapType settings = keyframe.get("value") instanceof MapType map ? map : new MapType();
            MapType copy = keyframe.copy().asMap();
            Object result = value.apply(settings);

            if (result instanceof Boolean flag)
            {
                copy.putBool("value", flag);
            }
            else
            {
                copy.putFloat("value", (Float) result);
            }

            keys.add(copy);
        }

        MapType channel = new MapType();

        channel.putString("type", type);
        channel.put("keyframes", keys);

        return channel;
    }

    /** The blend brightness of a keyframe value, in the 3.0 meaning; a fixed keyframe keeps its blend for the moments it is off. */
    private static float brightnessOf(BaseType value)
    {
        if (value instanceof MapType settings)
        {
            return legacy(settings.getFloat("brightness"));
        }

        return legacy(value != null && value.isNumeric() ? value.asNumeric().floatValue() : 0F);
    }

    private static float legacy(float brightness)
    {
        return 1F - MathUtils.clamp(brightness, 0F, 1F);
    }
}

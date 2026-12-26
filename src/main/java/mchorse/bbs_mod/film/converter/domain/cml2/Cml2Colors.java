package mchorse.bbs_mod.film.converter.domain.cml2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.FloatType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.forms.PoseTransformMigrator;
import mchorse.bbs_mod.film.converter.domain.fs.FsModifiers;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;
import java.util.Map;

/**
 * The colors of CML 2, which were a number or a map with the brightness, the contrast, the hue and the saturation next to it. 3.0 reads
 * the number alone, and the rest is a Color Grade modifier.
 */
public final class Cml2Colors
{
    public static final String FIELD = "color";

    private static final int WHITE = 0xFFFFFFFF;

    /** The adjustments and what their neutral 0 is in the modifier. */
    private static final Map<String, Float> ADJUSTMENTS = Map.of("brightness", 0F, "contrast", 1F, "hue", 0F, "saturation", 1F);
    private static final List<String> MASKS = List.of("transform", "brightnessTransform", "contrastTransform", "hueTransform", "saturationTransform");

    /** Converts the colors of a form, in place. */
    public static void form(MapType form, String place, FsModifiers modifiers, MigrationContext context)
    {
        opacity(form);

        for (String key : List.copyOf(form.keys()))
        {
            if (!isColor(key) || !(form.get(key) instanceof MapType color))
            {
                continue;
            }

            if (key.equals(FIELD) && isAdjusted(color))
            {
                MapType modifier = modifier(place, modifiers);

                for (Map.Entry<String, Float> entry : ADJUSTMENTS.entrySet())
                {
                    modifier.putFloat(entry.getKey(), entry.getValue() + color.getFloat(entry.getKey()));
                }
            }

            report(key, color, context);
            form.putInt(key, PoseTransformMigrator.argb(color));
        }
    }

    /**
     * Converts the colors of a track, in place.
     *
     * @param modifiers null when the form of the track is not known
     */
    public static void track(String key, String place, MapType channel, FsModifiers modifiers, MapType keyed, MigrationContext context)
    {
        String field = key.substring(key.lastIndexOf('/') + 1);
        boolean adjusted = false;

        if (!channel.getString("type").equals("color"))
        {
            return;
        }

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType frame && frame.get("value") instanceof MapType color)
            {
                adjusted |= isAdjusted(color);
                report(field, color, context);
            }
        }

        if (adjusted && field.equals(FIELD) && modifiers != null)
        {
            MapType modifier = modifier(place, modifiers);

            for (Map.Entry<String, Float> entry : ADJUSTMENTS.entrySet())
            {
                FsModifiers.key(keyed, modifier, entry.getKey(), channel,
                    (value) -> new FloatType(entry.getValue() + (value instanceof MapType color ? color.getFloat(entry.getKey()) : 0F)), context);
            }
        }
        else if (adjusted)
        {
            context.issue("archived_field", field + ".adjustments");
        }

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType frame && frame.get("value") instanceof MapType color)
            {
                frame.putInt("value", PoseTransformMigrator.argb(color));
            }
        }
    }

    private static boolean isColor(String key)
    {
        return key.equals(FIELD) || key.endsWith("_color") || key.endsWith("Color");
    }

    private static boolean isAdjusted(MapType color)
    {
        return ADJUSTMENTS.keySet().stream().anyMatch((key) -> color.getFloat(key) != 0F);
    }

    /** What had an area of its own applies to the whole form in 3.0. */
    private static void report(String field, MapType color, MigrationContext context)
    {
        for (String mask : MASKS)
        {
            if (color.has(mask))
            {
                context.issue("approximation", field + "." + mask);
            }
        }

        if (!field.equals(FIELD) && isAdjusted(color))
        {
            context.issue("archived_field", field + ".adjustments");
        }
    }

    /** The oldest forms had their opacity apart, and the alpha of the color was how strong the tint was. */
    private static void opacity(MapType form)
    {
        BaseType opacity = form.get("opacity");

        form.remove("opacity");

        if (opacity == null || !opacity.isNumeric())
        {
            return;
        }

        MapType color = form.get(FIELD) instanceof MapType map ? map : new MapType();

        if (!color.has(FIELD))
        {
            color.putInt(FIELD, form.getInt(FIELD, WHITE));
        }

        if (!color.has("blend_a"))
        {
            color.putFloat("blend_a", color.has("a") ? color.getFloat("a") : (color.getInt(FIELD) >>> 24) / 255F);
        }

        color.putFloat("a", opacity.asNumeric().floatValue());
        form.put(FIELD, color);
    }

    private static MapType modifier(String place, FsModifiers modifiers)
    {
        MapType modifier = modifiers.get(place, "color_grade", "form");
        MapType target = new MapType();

        target.putString("scope", "form");
        target.put("targets", new ListType());
        target.putBool("include_body_parts", false);
        modifier.put("target", target);

        return modifier;
    }

    /** Whether a color, in either shape, is the white that tints nothing. */
    public static boolean isWhite(BaseType color)
    {
        int value = color instanceof MapType map ? PoseTransformMigrator.argb(map) : color != null && color.isNumeric() ? color.asNumeric().intValue() : WHITE;

        return (value & 0xFFFFFF) == 0xFFFFFF;
    }

    private Cml2Colors()
    {}
}

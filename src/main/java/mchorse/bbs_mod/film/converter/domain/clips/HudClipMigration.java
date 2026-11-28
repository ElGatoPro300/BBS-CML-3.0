package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.DataStringifier;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.data.types.StringType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;

import java.util.Map;
import java.util.Set;

/** Shared typed HUD properties; names refer to serialized IDs, never displayed labels. */
public final class HudClipMigration
{
    private static final Set<String> FLAGS = Set.of("right_offhand", "hardcore", "regeneration", "hunger_effect", "shadow", "text_shadow", "opaque", "image_right");
    private static final Set<String> COLORS = Set.of("tint", "color", "text_color", "background");
    private static final Set<String> PLACEMENT = Set.of("x", "y", "width", "height", "anchorX", "anchorY", "windowX", "windowY", "opacity", "rotation", "rotationX", "rotationY");

    private HudClipMigration()
    {}

    public static void content(MapType source, MapType result, Map<String, String> names)
    {
        MapType content = result.getMap("content");
        boolean animated = source.getBool("use_keyframes", true);
        MapType uniform = source.getMap("uniform");
        for (Map.Entry<String, String> entry : names.entrySet())
        {
            String old = entry.getKey();
            String id = entry.getValue();
            MapType property = content.getMap(id);
            String factory = id.equals("text") || isItem(id) ? "string"
                : COLORS.contains(id) ? "color" : FLAGS.contains(id) && !id.equals("shadow") || id.startsWith("show_") ? "boolean" : "double";
            if (source.getString("type").contains("boss") && id.equals("shadow")) factory = "boolean";
            BaseType data = source.get(old);
            if (data != null)
            {
                if (KeyframeChannelMigrator.isChannel(data))
                {
                    MapType track = KeyframeChannelMigrator.channel(data, factory, 1D);
                    if (isItem(id)) stringifyItems(track.getList("keyframes"));
                    property.put(id, track);
                }
                else
                {
                    property.put("value", itemValue(id, data));
                }
            }
            if (uniform.has(old)) property.put("value", itemValue(id, uniform.get(old)));
            if (!property.elements.isEmpty()) content.put(id, property);
            result.remove(old);
        }
        result.put("content", content);
        result.putBool("animate_content", animated);
    }

    private static boolean isItem(String id)
    {
        return id.startsWith("slot_") || id.equals("offhand");
    }

    private static BaseType itemValue(String id, BaseType value)
    {
        if (isItem(id) && !value.isString())
        {
            DataStringifier writer = new DataStringifier();
            writer.wrapKeysInQuotes = true;
            return new StringType(writer.toString(value));
        }
        return value.copy();
    }

    private static void stringifyItems(ListType keys)
    {
        for (BaseType data : keys)
        {
            if (data instanceof MapType key && key.has("value")) key.put("value", itemValue("offhand", key.get("value")));
        }
    }

    public static void layout(MapType source, MapType result, int width, int height, MigrationContext context)
    {
        MapType layout = source.getMap("layout");
        if (KeyframeChannelMigrator.isChannel(source.get("layout")))
        {
            context.issue("approximation", "layout");
            layout = new MapType();
        }
        MapType uniform = layout.has("uniform") ? layout.getMap("uniform") : new MapType();
        if (!uniform.has("width")) uniform.putDouble("width", width / 960D * 100D);
        if (!uniform.has("height")) uniform.putDouble("height", height / 540D * 100D);
        boolean animated = source.getBool("use_keyframes", true);
        MapType oldUniform = source.getMap("uniform");
        for (String id : PLACEMENT)
        {
            BaseType data = source.get(id);
            if (data != null)
            {
                if (KeyframeChannelMigrator.isChannel(data)) layout.put(id, KeyframeChannelMigrator.channel(data, "double", 1D));
                else uniform.put(id, data.copy());
            }
            if (oldUniform.has(id)) uniform.put(id, oldUniform.get(id).copy());
            result.remove(id);
        }
        layout.put("uniform", uniform);
        layout.putBool("uniform_size", source.getBool("uniform_size", true));
        layout.putBool("uniform_seeded", true);
        layout.putBool("use_keyframes", animated);
        result.put("layout", layout);
        result.remove("uniform");
        result.remove("use_keyframes");
        result.remove("uniform_seeded");
    }

    public static double initial(BaseType data, double fallback)
    {
        if (data != null && data.isNumeric()) return data.asNumeric().doubleValue();
        if (KeyframeChannelMigrator.isChannel(data))
        {
            ListType keys = KeyframeChannelMigrator.channel(data, "double", 1D).getList("keyframes");
            if (!keys.isEmpty()) return keys.get(0).asMap().getDouble("value", fallback);
        }
        return fallback;
    }

    public static void placement(MapType result, String id, double multiplier, double fallback)
    {
        MapType layout = result.getMap("layout");
        MapType uniform = layout.getMap("uniform");
        uniform.putDouble(id, uniform.getDouble(id, fallback) * multiplier);
        if (layout.has(id)) layout.put(id, KeyframeChannelMigrator.channel(layout.get(id), "double", multiplier));
    }
}

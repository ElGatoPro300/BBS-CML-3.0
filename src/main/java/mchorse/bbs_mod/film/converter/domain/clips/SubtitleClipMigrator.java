package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.List;
import java.util.Map;

public final class SubtitleClipMigrator
{
    private SubtitleClipMigrator()
    {}

    public static MapType migrate(MapType source, MigrationContext context)
    {
        MapType result = source.copy().asMap();
        result.putString("type", "bbs:subtitle");
        if (source.has("content") && source.has("layout")) return result;
        HudClipMigration.content(source, result, Map.ofEntries(
            Map.entry("text", "text"), Map.entry("size", "size"), Map.entry("color", "color"),
            Map.entry("textShadow", "text_shadow"), Map.entry("background", "background"),
            Map.entry("backgroundOffset", "padding"), Map.entry("lineHeight", "line_height"),
            Map.entry("maxWidth", "max_width"), Map.entry("shadow", "shadow"),
            Map.entry("shadowOpaque", "opaque"), Map.entry("imageRight", "image_right"), Map.entry("imageScale", "image_scale")));
        MapType content = result.getMap("content");
        defaults(content, "size", 10D);
        defaults(content, "max_width", 0D);
        HudClipMigration.layout(source, result, 480, 100, context);
        MapType placement = result.getMap("layout").getMap("uniform");
        for (String key : List.of("anchorX", "anchorY", "windowX", "windowY"))
        {
            if (!placement.has(key)) placement.putDouble(key, 0.5D);
        }
        if (!placement.has("y")) placement.putDouble("y", 0D);
        MapType text = content.getMap("text");
        if (!text.has("value")) text.putString("value", source.getString("title"));
        content.put("text", text);
        boolean animated = source.getBool("use_keyframes", true);
        result.putBool("legacy_layout", true);
        if (!animated)
        {
            MapType uniform = result.getMap("layout").getMap("uniform");
            for (String key : List.of("x", "y", "anchorX", "anchorY", "windowX", "windowY"))
            {
                if (uniform.has(key)) result.put(key, uniform.get(key).copy());
            }
        }

        return result;
    }

    private static void defaults(MapType content, String id, double value)
    {
        MapType property = content.getMap(id);
        if (!property.has("value")) property.putDouble("value", value);
        content.put(id, property);
    }
}

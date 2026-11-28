package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.Map;

public final class BossBarClipMigrator
{
    private BossBarClipMigrator() {}
    public static MapType migrate(MapType source, MigrationContext context)
    {
        MapType result = source.copy().asMap();
        result.putString("type", "bbs:boss_bar");
        if (source.has("content") && source.has("layout")) return result;
        HudClipMigration.content(source, result, Map.of("text", "text", "progress", "progress", "color", "tint", "text_color", "text_color", "text_size", "text_size", "style", "style", "shadow", "shadow"));
        HudClipMigration.layout(source, result, 182, 48, context);
        double zoom = HudClipMigration.initial(source.get("boss_zoom"), 5D);
        result.getMap("layout").getMap("uniform").putDouble("width", HudClipMigration.initial(source.get("width"), 1D));
        result.getMap("layout").getMap("uniform").putDouble("height", HudClipMigration.initial(source.get("height"), 100D));
        HudClipMigration.placement(result, "x", 0.5D, 0D);
        HudClipMigration.placement(result, "y", 0.5D, 100D);
        HudClipMigration.placement(result, "width", 182D * zoom / 1920D * 100D, 1D);
        HudClipMigration.placement(result, "height", 48D * zoom / 1080D, 100D);
        MapType uniform = result.getMap("layout").getMap("uniform");
        uniform.putDouble("anchorY", 0D);
        uniform.putDouble("windowY", 0D);
        MapType palette = new MapType();
        palette.putDouble("value", 6D);
        result.getMap("content").put("palette", palette);
        if (!result.getMap("content").has("text"))
        {
            MapType text = new MapType();
            text.putString("value", source.getString("title"));
            result.getMap("content").put("text", text);
        }
        /* Old zoom multiplies independent width/height/text channels. Needs visual review. */
        if (!source.has("layout")) context.issue("approximation", "boss_zoom");
        result.remove("boss_zoom");
        return result;
    }
}

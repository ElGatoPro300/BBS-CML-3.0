package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class HotbarClipMigrator
{
    private HotbarClipMigrator() {}
    public static MapType migrate(MapType source, MigrationContext context)
    {
        MapType result = source.copy().asMap();
        result.putString("type", "bbs:hotbar");
        if (source.has("content") && source.has("layout") && !KeyframeChannelMigrator.isChannel(source.get("layout"))) return result;
        Map<String, String> names = new LinkedHashMap<>();
        for (String id : "selected_slot offhand right_offhand health max_health absorption heart_type hardcore regeneration armor hunger saturation hunger_effect air experience level mount_health mount_max_health horse_jump attack_cooldown show_hotbar show_health show_armor show_hunger show_air show_experience show_mount_health show_horse_jump show_attack_cooldown".split(" ")) names.put(id, id);
        for (int i = 0; i < 9; i++) names.put("slot_" + i, "slot_" + i);
        names.putAll(Map.of("offhand_slot", "offhand", "health_container", "max_health", "heart_regeneration", "regeneration", "experience_level", "level", "mount_health_container", "mount_max_health"));
        HudClipMigration.content(source, result, names);
        HudClipMigration.layout(source, result, 244, 120, context);
        legacyLayout(source, result);
        if (source.has("absorption_container")) context.issue("archived_field", "absorption_container");
        result.remove("absorption_container");
        return result;
    }

    private static void legacyLayout(MapType source, MapType result)
    {
        MapType layout = result.getMap("layout");
        MapType uniform = layout.getMap("uniform");
        ListType placement = source.getMap("uniform").getList("layout");
        double x = placement.size() >= 3 ? placement.getDouble(0) : 0D;
        double y = placement.size() >= 3 ? placement.getDouble(1) : 0D;
        double scale = placement.size() >= 3 ? Math.max(0.05D, placement.getDouble(2)) : 1D;
        uniform.putDouble("x", x / 2D);
        uniform.putDouble("y", (y - 31D + 22D * scale) / 2D);
        uniform.putDouble("width", 244D / 1920D * 100D * scale);
        uniform.putDouble("height", 120D / 1080D * 100D * scale);
        uniform.putDouble("anchorY", 1D);
        uniform.putDouble("windowY", 1D);
        if (!KeyframeChannelMigrator.isChannel(source.get("layout"))) return;
        MapType original = KeyframeChannelMigrator.channel(source.get("layout"), "vector4f", 1D);
        Map<String, Double> factors = Map.of("x", 0.5D, "y", 1D, "width", 244D / 1920D * 100D, "height", 120D / 1080D * 100D);
        for (Map.Entry<String, Double> entry : factors.entrySet())
        {
            MapType track = original.copy().asMap();
            track.putString("type", "double");
            boolean combined = entry.getKey().equals("y");
            int axis = entry.getKey().equals("x") ? 0 : combined ? 1 : 2;
            for (BaseType data : track.getList("keyframes"))
            {
                MapType key = data.asMap();
                ListType vector = key.getList("value");
                key.putDouble("value", combined ? (vector.getDouble(1) - 31D + 22D * vector.getDouble(2)) / 2D : vector.getDouble(axis));
                for (String handle : List.of("lx", "ly", "rx", "ry"))
                {
                    ListType handles = key.getList(handle + "_m");
                    if (handles.size() > axis)
                    {
                        double value = handles.getDouble(axis);
                        if (combined && handle.endsWith("y") && handles.size() > 2) value = (value + 22D * handles.getDouble(2)) / 2D;
                        key.putDouble(handle, value);
                    }
                    key.remove(handle + "_m");
                }
            }
            layout.put(entry.getKey(), KeyframeChannelMigrator.channel(track, "double", entry.getValue()));
        }
        /* Per-axis interpolation or different Bezier times need visual review (reported by the caller). */
        layout.remove("keyframes");
        layout.remove("type");
    }
}

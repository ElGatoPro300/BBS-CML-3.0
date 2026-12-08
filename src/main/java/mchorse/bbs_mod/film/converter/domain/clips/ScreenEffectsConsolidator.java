package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;

import java.util.Map;
import java.util.Set;

/** Keeps each effect's own range, layer and envelope, including overlapping clips. */
public final class ScreenEffectsConsolidator
{
    private static final Set<String> TYPES = Set.of("color", "vignette", "grain", "letterbox", "eye", "cinematic", "effects");

    private ScreenEffectsConsolidator()
    {}

    public static boolean isScreenClipType(String type)
    {
        return TYPES.contains(type.startsWith("bbs:") ? type.substring(4) : type);
    }

    public static MapType migrate(MapType source, MigrationContext context)
    {
        String type = source.getString("type").replaceFirst("^bbs:", "");
        MapType result = source.copy().asMap();
        if (type.equals("effects"))
        {
            result.putString("type", "bbs:effects");
            return result;
        }
        MapType channels = new MapType();
        result.putString("type", "bbs:effects");
        result.putBool("animated", true);
        result.put("channels", channels);
        switch (type)
        {
            case "color" ->
            {
                for (String key : Set.of("brightness", "contrast", "saturation", "hue"))
                {
                    copy(source, channels, key, "grade." + key, key.equals("hue") ? 1D : 0.25D, "double");
                }
                copy(source, channels, "overlayAlpha", "color.opacity", 0.25D, "double");
                channels.put("color.tint", KeyframeChannelMigrator.channel(new IntType(source.getInt("overlayColor", -16777216)), "color", 1D));
                for (String key : Set.of("liftR", "liftG", "liftB", "gammaR", "gammaG", "gammaB", "gainR", "gainG", "gainB"))
                {
                    if (source.has(key)) context.issue("approximation", key);
                }
            }
            case "vignette", "grain" ->
            {
                copy(source, channels, "strength", type + ".strength", 0.25D, "double");
                String key = type.equals("grain") ? "size" : "smoothness";
                copy(source, channels, key, type + "." + key, 0.25D, "double");
                copy(source, channels, "color", type + ".color", 1D, "color");
            }
            case "letterbox", "eye" ->
            {
                MapType values = !source.getBool("use_keyframes", true) && source.has("uniform") ? source.getMap("uniform") : source;
                copy(values, channels, "size", type + ".size", type.equals("letterbox") ? 0.25D : 1D, "double");
                if (!channels.has(type + ".size")) copy(values, channels, "height", type + ".size", type.equals("letterbox") ? 0.25D : 1D, "double");
                for (String key : Set.of("width", "smoothness", "rotation", "zoom", "color"))
                {
                    if (!type.equals("letterbox") || !Set.of("width", "smoothness").contains(key))
                        copy(values, channels, key, type + "." + key, key.equals("smoothness") ? 0.25D : 1D, key.equals("color") ? "color" : "double");
                }
                copy(values, channels, "offsetX", type + ".offset_x", 1D, "double");
                copy(values, channels, "offsetY", type + ".offset_y", 1D, "double");
                context.issue("approximation", type);
            }
            case "cinematic" -> cinematic(source, channels, context);
            default -> context.issue("unsupported_type", source.getString("type"));
        }
        Set<String> migrated = switch (type)
        {
            case "color" -> Set.of("brightness", "contrast", "saturation", "hue", "overlayAlpha", "overlayColor");
            case "vignette" -> Set.of("strength", "smoothness", "color");
            case "grain" -> Set.of("strength", "size", "color");
            case "letterbox", "eye" -> Set.of("size", "height", "rotation", "zoom", "color", "offsetX", "offsetY", "uniform", "use_keyframes");
            default -> Set.of();
        };
        for (String id : migrated) result.remove(id);
        context.addScreenClipConsolidated();
        return result;
    }

    private static void cinematic(MapType source, MapType channels, MigrationContext context)
    {
        Map<String, String> names = Map.ofEntries(
            Map.entry("aberration", "aberration.strength"), Map.entry("aberration_angle", "aberration.angle"),
            Map.entry("aberration_directional", "aberration.directional"), Map.entry("aberration_radius", "aberration.radius"),
            Map.entry("aberration_hardness", "aberration.hardness"), Map.entry("aberration_balance", "aberration.balance"),
            Map.entry("aberration_green", "aberration.green"), Map.entry("aberration_spectrum", "aberration.spectrum"),
            Map.entry("lensDistortion", "lens.distortion"), Map.entry("lens_hardness", "lens.hardness"),
            Map.entry("lens_sharpen", "lens.sharpen"), Map.entry("lens_distance_factor", "lens.distance_factor"), Map.entry("vhs", "vhs.strength"), Map.entry("vintage", "vintage.strength"),
            Map.entry("radialBlur", "blur.radial"), Map.entry("rain", "rain.strength"), Map.entry("dust", "vintage.dust"),
            Map.entry("lightLeak", "light_leak.strength"), Map.entry("heat_strength", "heat.strength"),
            Map.entry("heat_speed", "heat.speed"), Map.entry("heat_scale", "heat.scale"));
        Set<String> scaled = Set.of("aberration", "lensDistortion", "vhs", "vintage", "radialBlur", "rain", "dust", "lightLeak", "heat_strength");
        for (Map.Entry<String, String> entry : names.entrySet())
        {
            copy(source, channels, entry.getKey(), entry.getValue(), scaled.contains(entry.getKey()) ? 0.25D : 1D, "double");
        }
        context.issue("approximation", "cinematic");
        for (String key : Set.of("aberration_center_x", "aberration_center_y", "lens_distance_factor", "lens_radius"))
        {
            if (source.has(key)) context.issue("archived_field", key);
        }
    }

    private static void copy(MapType source, MapType target, String from, String to, double scale, String factory)
    {
        if (source.has(from))
        {
            MapType channel = KeyframeChannelMigrator.channel(source.get(from), factory, scale);
            if (!channel.getList("keyframes").isEmpty()) target.put(to, channel);
        }
    }
}

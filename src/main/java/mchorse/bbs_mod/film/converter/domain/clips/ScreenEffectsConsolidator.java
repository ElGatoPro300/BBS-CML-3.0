package mchorse.bbs_mod.film.converter.domain.clips;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.IntType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.cml2.Cml2ColorWheels;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.colors.Color;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

/** Keeps each effect's own range, layer and envelope, including overlapping clips. */
public final class ScreenEffectsConsolidator
{
    private static final Set<String> TYPES = Set.of("color", "vignette", "grain", "letterbox", "eye", "cinematic", "effects");
    /** CML 2 showed most of the strengths four times bigger than they were. */
    private static final double SCALE = 0.25D;

    /** The tracks of the cinematic clip that say how strong an effect is. */
    private static final Map<String, String> CINEMATIC_STRENGTHS = Map.of(
        "aberration", "aberration.strength", "lensDistortion", "lens.distortion", "vhs", "vhs.strength", "vintage", "vintage.strength",
        "radialBlur", "blur.radial", "rain", "rain.strength", "dust", "vintage.dust", "lightLeak", "light_leak.strength", "heat_strength", "heat.strength"
    );
    private static final Map<String, String> CINEMATIC_SHAPES = Map.of(
        "aberration_angle", "aberration.angle", "aberration_directional", "aberration.directional", "aberration_radius", "aberration.radius",
        "aberration_hardness", "aberration.hardness", "aberration_balance", "aberration.balance", "aberration_green", "aberration.green",
        "aberration_spectrum", "aberration.spectrum", "lens_hardness", "lens.hardness", "lens_distance_factor", "lens.distance_factor"
    );
    /** The effects that 3.0 draws in another way. */
    private static final List<String> REDRAWN = List.of("vhs", "radialBlur", "rain", "dust", "lightLeak");

    /** The values a bar and an eyelid have where nothing is written. */
    private static final Map<String, Double> MASK = Map.of("width", 1D, "smoothness", 0D, "rotation", 0D, "zoom", 1D, "offsetX", 0D, "offsetY", 0D);
    private static final double BAR_HEIGHT = 0.4D;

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

        result.putString("type", "bbs:effects");

        if (type.equals("effects"))
        {
            return result;
        }

        MapType channels = new MapType();

        result.putBool("animated", true);
        result.put("channels", channels);

        switch (type)
        {
            case "color" -> color(source, result, channels, context);
            case "vignette" ->
            {
                copy(source, channels, "strength", "vignette.strength", SCALE, "double");
                copy(source, channels, "smoothness", "vignette.smoothness", SCALE, "double");
                copy(source, channels, "color", "vignette.color", 1D, "color");
                remove(result, "strength", "smoothness", "color");
            }
            case "grain" ->
            {
                copy(source, channels, "strength", "grain.strength", SCALE, "double");
                copy(source, channels, "size", "grain.size", SCALE, "double");
                remove(result, "strength", "size", "color");
            }
            case "letterbox" -> letterbox(source, result, channels, context);
            case "eye" -> eye(source, result, channels, context);
            case "cinematic" -> cinematic(source, result, channels, context);
            default -> context.issue("unsupported_type", source.getString("type"));
        }

        fade(source, type, channels, context);
        context.addScreenClipConsolidated();

        return result;
    }

    private static void color(MapType source, MapType result, MapType channels, MigrationContext context)
    {
        for (String key : List.of("brightness", "contrast", "saturation", "hue"))
        {
            copy(source, channels, key, "grade." + key, key.equals("hue") ? 1D : SCALE, "double");
            result.remove(key);
        }

        copy(source, channels, "overlayAlpha", "color.opacity", SCALE, "double");
        channels.put("color.tint", KeyframeChannelMigrator.channel(new IntType(source.getInt("overlayColor", Colors.A100)), "color", 1D));
        remove(result, "overlayAlpha", "overlayColor");
        Cml2ColorWheels.migrate(source, channels, context);
        Cml2ColorWheels.remove(result);
    }

    /** The bars, whose values come from the tracks or, without them, from the fields of the clip. */
    private static void letterbox(MapType source, MapType result, MapType channels, MigrationContext context)
    {
        MapType uniform = source.getMap("uniform");
        boolean keyed = source.getBool("use_keyframes", true);
        MapType values = new MapType();

        /* The older films wrote the height in the size */
        if (keyed && !has(source, "height") && has(source, "size"))
        {
            values.put("height", source.get("size"));
        }

        for (String key : List.of("height", "color", "width", "smoothness", "rotation", "zoom", "offsetX", "offsetY"))
        {
            if (keyed && has(source, key))
            {
                values.put(key, source.get(key));
            }
            else if (!values.has(key) && (!keyed || source.getBool("uniform_seeded")) && uniform.has(key))
            {
                values.put(key, uniform.get(key));
            }
        }

        if (!values.has("height"))
        {
            values.putDouble("height", BAR_HEIGHT);
        }

        copy(values, channels, "height", "letterbox.size", SCALE, "double");
        mask(values, channels, "letterbox");
        tint(values, channels, "letterbox.color", null);

        for (String key : List.of("width", "smoothness"))
        {
            if (changes(values.get(key), MASK.get(key)))
            {
                context.issue("archived_field", "letterbox." + key);
            }
        }

        remove(result, "size", "height", "color", "rotation", "zoom", "offsetX", "offsetY", "uniform", "uniform_seeded", "use_keyframes");
    }

    /** The eyelids: what closes them was called the height, and the size did nothing. */
    private static void eye(MapType source, MapType result, MapType channels, MigrationContext context)
    {
        copy(source, channels, "height", "eye.size", 1D, "double");
        copy(source, channels, "width", "eye.width", 1D, "double");
        mask(source, channels, "eye");
        tint(source, channels, "eye.color", source.get("color_opacity"));

        if (has(source, "smoothness"))
        {
            copy(source, channels, "smoothness", "eye.smoothness", SCALE, "double");
        }
        else
        {
            constant(channels, "eye.smoothness", 0D);
        }

        remove(result, "size", "height", "width", "smoothness", "color", "color_opacity", "rotation", "zoom", "offsetX", "offsetY");
    }

    private static void mask(MapType values, MapType channels, String effect)
    {
        copy(values, channels, "rotation", effect + ".rotation", 1D, "double");
        copy(values, channels, "zoom", effect + ".zoom", 1D, "double");
        copy(values, channels, "offsetX", effect + ".offset_x", 1D, "double");
        copy(values, channels, "offsetY", effect + ".offset_y", 1D, "double");
    }

    /** The color of a mask, which was as opaque as its opacity said whatever its own alpha. */
    private static void tint(MapType values, MapType channels, String id, BaseType opacity)
    {
        MapType color = KeyframeChannelMigrator.channel(has(values, "color") ? values.get("color") : new IntType(Colors.A100), "color", 1D);
        KeyframeChannel<Double> alpha = FsChannels.numbers(opacity == null ? new MapType() : KeyframeChannelMigrator.channel(opacity, "double", 1D));
        boolean still = alpha.getKeyframes().stream().map((key) -> key.getValue()).distinct().count() <= 1L;

        if (still)
        {
            for (BaseType data : color.getList("keyframes"))
            {
                if (data instanceof MapType key)
                {
                    key.put("value", new IntType(Colors.setA(key.getInt("value"), alpha.interpolate(0F, 1D).floatValue())));
                }
            }

            channels.put(id, color);

            return;
        }

        KeyframeChannel<Color> colors = FsChannels.read(color, KeyframeFactories.COLOR);
        MapType joined = FsChannels.create("color");
        int last = (int) Math.ceil(Math.max(FsChannels.lastTick(color), alpha.getKeyframes().get(alpha.getKeyframes().size() - 1).getTick()));

        for (float tick : FsChannels.ticks(0, last, List.of(colors, alpha)))
        {
            FsChannels.sample(joined, tick, new IntType(Colors.setA(colors.interpolate(tick, null).getARGBColor(), alpha.interpolate(tick, 1D).floatValue())));
        }

        channels.put(id, joined);
    }

    private static void cinematic(MapType source, MapType result, MapType channels, MigrationContext context)
    {
        CINEMATIC_STRENGTHS.forEach((from, to) -> copy(source, channels, from, to, SCALE, "double"));
        CINEMATIC_SHAPES.forEach((from, to) -> copy(source, channels, from, to, 1D, "double"));

        /* Without their tracks these had values that are not the ones of 3.0 */
        if (channels.has("heat.strength"))
        {
            constant(channels, "heat.speed", SCALE);
            constant(channels, "heat.scale", SCALE);
            copy(source, channels, "heat_speed", "heat.speed", SCALE, "double");
            copy(source, channels, "heat_scale", "heat.scale", SCALE, "double");
        }

        if (channels.has("lens.distortion"))
        {
            constant(channels, "lens.sharpen", 1D);
            copy(source, channels, "lens_sharpen", "lens.sharpen", 1D, "double");
        }

        if (has(source, "lens_radius"))
        {
            channels.put("lens.radius_x", radius(source.get("lens_radius"), "x"));
            channels.put("lens.radius_y", radius(source.get("lens_radius"), "y"));
        }

        for (String key : REDRAWN)
        {
            if (changes(source.get(key), 0D))
            {
                context.issue("approximation", key);
            }
        }

        for (String key : List.of("aberration_center_x", "aberration_center_y"))
        {
            if (changes(source.get(key), 0.5D))
            {
                context.issue("archived_field", key);
            }
            else
            {
                result.remove(key);
            }
        }

        CINEMATIC_STRENGTHS.keySet().forEach(result::remove);
        CINEMATIC_SHAPES.keySet().forEach(result::remove);
        remove(result, "heat_speed", "heat_scale", "lens_sharpen", "lens_radius");
    }

    /** One side of the lens, which the older films had as one number for both. */
    private static MapType radius(BaseType source, String side)
    {
        ToDoubleFunction<BaseType> value = (data) -> data instanceof MapType map ? map.getDouble(side, 1D)
            : data != null && data.isNumeric() ? data.asNumeric().doubleValue() : 1D;
        MapType channel = KeyframeChannelMigrator.channel(source, "double", 1D);

        for (BaseType data : channel.getList("keyframes"))
        {
            if (data instanceof MapType key)
            {
                key.put("value", new DoubleType(Math.max(0D, value.applyAsDouble(key.get("value")))));
            }
        }

        return channel;
    }

    /** A clip that fades in took only its strength with it; in 3.0 the shape of the effect goes too. */
    private static void fade(MapType source, String type, MapType channels, MigrationContext context)
    {
        if (!source.getMap("envelope").getBool("enabled"))
        {
            return;
        }

        Map<String, Double> neutral = new HashMap<>();

        neutral.put("eye.size", 0D);
        neutral.put("eye.width", 1D);
        neutral.put("eye.smoothness", 0.5D);
        neutral.put("vignette.smoothness", 0.5D);
        neutral.put("grain.size", 1D);
        neutral.put("heat.speed", 1D);
        neutral.put("heat.scale", 10D);
        neutral.put("lens.hardness", 1D);
        neutral.put("lens.radius_x", 1D);
        neutral.put("lens.radius_y", 1D);
        neutral.put("aberration.angle", 0D);
        neutral.put("aberration.directional", 0D);
        neutral.put("aberration.radius", 1D);
        neutral.put("aberration.hardness", 1D);
        neutral.put("aberration.balance", 0D);
        neutral.put("aberration.green", 0D);
        neutral.put("aberration.spectrum", 0D);

        for (String mask : List.of("letterbox", "eye"))
        {
            neutral.put(mask + ".rotation", 0D);
            neutral.put(mask + ".zoom", 1D);
            neutral.put(mask + ".offset_x", 0D);
            neutral.put(mask + ".offset_y", 0D);
        }

        if (neutral.entrySet().stream().anyMatch((entry) -> changes(channels.get(entry.getKey()), entry.getValue())))
        {
            context.issue("approximation", type + ".envelope");
        }
    }

    /** Whether a track or a number is ever something else than a value. */
    private static boolean changes(BaseType data, double value)
    {
        return data != null && FsChannels.numbers(KeyframeChannelMigrator.channel(data, "double", 1D)).getKeyframes().stream()
            .anyMatch((key) -> Math.abs(key.getValue() - value) > 1.0E-6D);
    }

    private static boolean has(MapType source, String key)
    {
        return source.has(key) && !KeyframeChannelMigrator.channel(source.get(key), "double", 1D).getList("keyframes").isEmpty();
    }

    private static void constant(MapType channels, String id, double value)
    {
        channels.put(id, KeyframeChannelMigrator.channel(new DoubleType(value), "double", 1D));
    }

    private static void remove(MapType clip, String... keys)
    {
        List.of(keys).forEach(clip::remove);
    }

    private static void copy(MapType source, MapType target, String from, String to, double scale, String factory)
    {
        if (has(source, from))
        {
            target.put(to, KeyframeChannelMigrator.channel(source.get(from), factory, scale));
        }
    }
}

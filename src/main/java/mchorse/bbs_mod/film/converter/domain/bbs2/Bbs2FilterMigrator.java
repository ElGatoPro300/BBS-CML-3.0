package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;

import java.util.HashSet;
import java.util.Set;

/**
 * Converts a BBS 2 {@code bbs:filter} clip into a 3.0 {@code bbs:effects} clip.
 *
 * <p>Each BBS 2 filter maps to its 3.0 {@link EffectsClip} channel group; duplicate filter types in one clip or unknown filter
 * types are reported so nothing is lost silently.</p>
 */
public final class Bbs2FilterMigrator
{
    private Bbs2FilterMigrator()
    {}

    public static MapType migrate(MapType clip, MigrationContext context)
    {
        MapType out = Bbs2MovementMigrator.baseClip(clip, "bbs:effects");
        MapType channels = new MapType();
        Set<String> seen = new HashSet<>();

        if (clip.get("filters") instanceof ListType list)
        {
            for (BaseType entry : list)
            {
                if (entry instanceof MapType filter)
                {
                    applyFilter(filter, channels, seen, context);
                }
            }
        }
        else if (clip.has("filter"))
        {
            applyFilter(clip, channels, seen, context);
        }

        out.put("channels", channels);

        return out;
    }

    private static void applyFilter(MapType filter, MapType channels, Set<String> seen, MigrationContext context)
    {
        String id = shortId(filter.has("id") ? filter.getString("id") : filter.getString("filter"));

        if (id.isEmpty())
        {
            return;
        }

        if (!seen.add(id))
        {
            context.issue("approximation", "filter.duplicate." + id);
        }

        switch (id)
        {
            case "exposure" -> putNumber(filter, "exposure", "value", channels, EffectsClip.GRADE_EXPOSURE, context);
            case "brightness" -> putNumber(filter, "brightness", "value", channels, EffectsClip.GRADE_BRIGHTNESS, context);
            case "contrast" -> putNumber(filter, "contrast", "value", channels, EffectsClip.GRADE_CONTRAST, context);
            case "hue" -> putNumber(filter, "hue", "value", channels, EffectsClip.GRADE_HUE, context);
            case "saturation" -> putNumber(filter, "saturation", "value", channels, EffectsClip.GRADE_SATURATION, context);
            case "temperature" -> putNumber(filter, "temperature", "value", channels, EffectsClip.GRADE_TEMPERATURE, context);
            case "tint" -> putNumber(filter, "tint", "value", channels, EffectsClip.GRADE_TINT, context);
            case "vibrance" -> putNumber(filter, "vibrance", "value", channels, EffectsClip.GRADE_VIBRANCE, context);
            case "levels" ->
            {
                putNumber(filter, "black", "in_black", channels, EffectsClip.GRADE_LEVELS_BLACK, context);
                putNumber(filter, "white", "in_white", channels, EffectsClip.GRADE_LEVELS_WHITE, context);
                putNumber(filter, "gamma", "midtone", channels, EffectsClip.GRADE_LEVELS_GAMMA, context);
            }
            case "bloom" ->
            {
                putNumber(filter, "strength", "intensity", channels, EffectsClip.BLOOM_STRENGTH, context);
                putNumber(filter, "threshold", null, channels, EffectsClip.BLOOM_THRESHOLD, context);
                putNumber(filter, "radius", null, channels, EffectsClip.BLOOM_RADIUS, context);
            }
            case "vignette" ->
            {
                putNumber(filter, "strength", "intensity", channels, EffectsClip.VIGNETTE_STRENGTH, context);
                putNumber(filter, "smoothness", "softness", channels, EffectsClip.VIGNETTE_SMOOTHNESS, context);
                putColor(filter, "color", channels, EffectsClip.VIGNETTE_COLOR, context);
            }
            case "chromatic_aberration" ->
            {
                putNumber(filter, "strength", "intensity", channels, EffectsClip.ABERRATION_STRENGTH, context);
                putNumber(filter, "angle", null, channels, EffectsClip.ABERRATION_ANGLE, context);
                putNumber(filter, "radius", null, channels, EffectsClip.ABERRATION_RADIUS, context);
            }
            case "fish_eye" ->
            {
                putNumber(filter, "distortion", "strength", channels, EffectsClip.LENS_DISTORTION, context);
                putNumber(filter, "radius_x", "radius", channels, EffectsClip.LENS_RADIUS_X, context);
                putNumber(filter, "radius_y", "radius", channels, EffectsClip.LENS_RADIUS_Y, context);
                putNumber(filter, "hardness", null, channels, EffectsClip.LENS_HARDNESS, context);
            }
            case "colorize" ->
            {
                putNumber(filter, "strength", "amount", channels, EffectsClip.GRADIENT_STRENGTH, context);
                putColor(filter, "color_a", channels, EffectsClip.GRADIENT_COLOR_A, context);
                putColor(filter, "color_b", channels, EffectsClip.GRADIENT_COLOR_B, context);
                putNumber(filter, "angle", null, channels, EffectsClip.GRADIENT_ANGLE, context);
            }
            case "pixelize" ->
            {
                putNumber(filter, "strength", null, channels, EffectsClip.PIXELATE_STRENGTH, context);
                putNumber(filter, "size", "pixel_size", channels, EffectsClip.PIXELATE_SIZE, context);
                putNumber(filter, "colors", null, channels, EffectsClip.PIXELATE_COLORS, context);

                if (!channels.has(EffectsClip.PIXELATE_STRENGTH) && channels.has(EffectsClip.PIXELATE_SIZE))
                {
                    channels.put(EffectsClip.PIXELATE_STRENGTH, Bbs2Values.singleKeyframe("double", new DoubleType(1D)));
                }
            }
            default -> context.issue("unsupported_type", "filter." + id);
        }
    }

    private static void putNumber(
        MapType filter,
        String primaryKey,
        String fallbackKey,
        MapType channels,
        String targetChannel,
        MigrationContext context
    )
    {
        BaseType raw = filter.has(primaryKey) ? filter.get(primaryKey)
            : fallbackKey != null && filter.has(fallbackKey) ? filter.get(fallbackKey) : null;

        if (raw == null)
        {
            return;
        }

        MapType channel = Bbs2Values.toChannel(raw, "double", context);

        if (channel != null)
        {
            channels.put(targetChannel, channel);
        }
    }

    private static void putColor(MapType filter, String key, MapType channels, String targetChannel, MigrationContext context)
    {
        if (!filter.has(key))
        {
            return;
        }

        MapType channel = Bbs2Values.toChannel(filter.get(key), "color", context);

        if (channel != null)
        {
            channels.put(targetChannel, channel);
        }
    }

    private static String shortId(String id)
    {
        return id.startsWith("bbs:") ? id.substring(4) : id;
    }
}

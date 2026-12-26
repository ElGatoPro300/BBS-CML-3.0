package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.film.converter.domain.tracks.ImageSizes;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Migrates BBS 2 camera clips and envelopes into 3.0 camera clips, allocating extra layers cleanly whenever a single BBS 2 clip
 * expands into multiple 3.0 clips ({@code movement}, {@code orbit}, {@code dolly_zoom}).
 */
public final class Bbs2CameraMigrator
{
    private Bbs2CameraMigrator()
    {}

    public static ListType migrate(ListType clips, ImageSizes sizes, MigrationContext context)
    {
        Bbs2OverlayClipMigrator overlays = new Bbs2OverlayClipMigrator(sizes);
        List<ClipGroup> groups = new ArrayList<>();

        for (int i = 0; i < clips.size(); i++)
        {
            context.path("$.camera[" + i + "]");

            if (!(clips.get(i) instanceof MapType raw))
            {
                context.issue("invalid_entry", "clip");

                continue;
            }

            MapType clip = raw.copy().asMap();
            int layer = clip.getInt("layer");

            normalizeCommon(clip, context);

            List<MapType> converted = migrateOne(clip, overlays, context);

            if (!converted.isEmpty())
            {
                groups.add(new ClipGroup(layer, converted));
            }
        }

        /* Compute cumulative extra layers needed per original layer so expanded clips never collide with clips above. */
        TreeMap<Integer, Integer> maxExtra = new TreeMap<>();

        for (ClipGroup group : groups)
        {
            int extra = group.clips.size() - 1;

            maxExtra.merge(group.layer, extra, Math::max);
        }

        TreeMap<Integer, Integer> baseLayer = new TreeMap<>();
        int shift = 0;

        for (Map.Entry<Integer, Integer> entry : maxExtra.entrySet())
        {
            baseLayer.put(entry.getKey(), entry.getKey() + shift);
            shift += entry.getValue();
        }

        groups.sort(Comparator.comparingInt((g) -> g.layer));

        ListType result = new ListType();

        for (ClipGroup group : groups)
        {
            int startLayer = baseLayer.getOrDefault(group.layer, group.layer);

            for (int i = 0; i < group.clips.size(); i++)
            {
                MapType out = group.clips.get(i);

                out.putInt("layer", startLayer + i);
                result.add(out);
                context.addCameraClip();
            }
        }

        return result;
    }

    private static void normalizeCommon(MapType clip, MigrationContext context)
    {
        if (clip.has("uuid"))
        {
            if (!clip.has("uid"))
            {
                clip.put("uid", clip.get("uuid"));
            }

            clip.remove("uuid");
        }

        if (clip.get("envelope") instanceof MapType envelope)
        {
            migrateEnvelope(envelope, context);
        }
    }

    private static void migrateEnvelope(MapType envelope, MigrationContext context)
    {
        if (envelope.getInt("mode") == 3 || envelope.has("factor"))
        {
            BaseType factor = envelope.get("factor");

            if (factor != null)
            {
                envelope.put("channel", Bbs2Values.toChannel(factor, "double", context));
                envelope.remove("factor");
            }

            envelope.putBool("keyframes", true);
            envelope.putInt("mode", 0);
        }
        else if (envelope.get("channel") instanceof MapType channel)
        {
            Bbs2Values.normalizeChannel(channel, context);
        }
    }

    private static List<MapType> migrateOne(MapType clip, Bbs2OverlayClipMigrator overlays, MigrationContext context)
    {
        String type = clip.getString("type");

        return switch (shortType(type))
        {
            case "movement" -> Bbs2MovementMigrator.migrate(clip, context);
            case "orbit" -> migrateOrbit(clip, context);
            case "look" -> List.of(migrateLook(clip, context));
            case "forward" -> List.of(migrateForward(clip));
            case "tracker" -> List.of(migrateTracker(clip, context));
            case "dolly_zoom" -> migrateDollyZoom(clip, context);
            case "shake" -> List.of(migrateShake(clip, context));
            case "remapper" -> List.of(migrateRemapper(clip, context));
            case "curve" -> List.of(migrateCurve(clip, context));
            case "subtitle", "image", "video" -> List.of(overlays.migrate(clip, context));
            case "filter" -> List.of(Bbs2FilterMigrator.migrate(clip, context));
            default -> List.of(unwrapSimpleClip(clip));
        };
    }

    private static List<MapType> migrateOrbit(MapType clip, MigrationContext context)
    {
        MapType driver = Bbs2MovementMigrator.baseClip(clip, "bbs:keyframe");
        MapType orbit = clip.copy().asMap();

        orbit.putString("type", "bbs:orbit");
        orbit.putBool("absolute", true);
        driver.remove("envelope");

        driver.put("yaw", Bbs2Values.toChannel(clip.get("yaw") != null ? clip.get("yaw") : new DoubleType(0D), "double", context));
        driver.put("pitch", Bbs2Values.toChannel(clip.get("pitch") != null ? clip.get("pitch") : new DoubleType(0D), "double", context));
        driver.put("z", Bbs2Values.toChannel(clip.get("distance") != null ? clip.get("distance") : new DoubleType(0D), "double", context));

        orbit.putFloat("yaw", 0F);
        orbit.putFloat("pitch", 0F);
        orbit.putFloat("distance", 0F);

        if (Bbs2Values.hasTrack(clip.get("offset")))
        {
            context.issue("approximation", "orbit.offset");
        }

        if (clip.has("offset"))
        {
            BaseType val = Bbs2Values.value(clip.get("offset"));

            if (val != null)
            {
                orbit.put("offset", val.copy());
            }
        }

        if (clip.get("envelope") instanceof MapType env && env.getBool("enabled"))
        {
            context.issue("approximation", "orbit.envelope");
        }

        return List.of(driver, orbit);
    }

    private static MapType migrateLook(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:look");

        if (clip.has("block") || clip.has("point"))
        {
            BaseType raw = clip.has("block") ? clip.get("block") : clip.get("point");

            if (Bbs2Values.hasTrack(raw))
            {
                context.issue("approximation", "look.point");
            }

            BaseType val = Bbs2Values.value(raw);

            if (val != null)
            {
                clip.put("block", val.copy());
            }

            clip.remove("point");

            if (!clip.has("atBlock") && !clip.has("selector"))
            {
                clip.putBool("atBlock", true);
            }
        }

        return unwrapSimpleClip(clip);
    }

    private static MapType migrateForward(MapType clip)
    {
        clip.putString("type", "bbs:look");
        clip.putBool("forward", true);

        return unwrapSimpleClip(clip);
    }

    private static MapType migrateTracker(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:tracker");

        boolean animated = false;

        animated |= migrateTrackerField(clip, "x", "x", context);
        animated |= migrateTrackerField(clip, "y", "y", context);
        animated |= migrateTrackerField(clip, "z", "z", context);
        animated |= migrateTrackerField(clip, "pitch", "pitch", context);
        animated |= migrateTrackerField(clip, "yaw", "yaw", context);
        animated |= migrateTrackerField(clip, "roll", "roll", context);
        animated |= migrateTrackerField(clip, "fov", "kf_fov", context);

        if (animated)
        {
            clip.putBool("use_keyframes", true);
        }

        return unwrapSimpleClip(clip);
    }

    private static boolean migrateTrackerField(MapType clip, String sourceKey, String channelKey, MigrationContext context)
    {
        if (!clip.has(sourceKey) || !Bbs2Values.hasTrack(clip.get(sourceKey)))
        {
            return false;
        }

        MapType channel = Bbs2Values.toChannel(clip.get(sourceKey), "double", context);

        clip.put(channelKey, channel);

        if (!sourceKey.equals(channelKey))
        {
            BaseType staticVal = Bbs2Values.value(clip.get(sourceKey));

            if (staticVal != null)
            {
                clip.put(sourceKey, staticVal.copy());
            }
        }

        return true;
    }

    private static List<MapType> migrateDollyZoom(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:dolly_zoom");

        if (!clip.has("fov"))
        {
            return List.of(unwrapSimpleClip(clip));
        }

        BaseType fov = clip.get("fov");

        clip.remove("fov");
        context.issue("approximation", "dolly_zoom.fov");

        if (Bbs2Values.hasTrack(fov))
        {
            MapType fovClip = Bbs2MovementMigrator.baseClip(clip, "bbs:keyframe");

            fovClip.putBool("additive", true);
            fovClip.put("fov", Bbs2MovementMigrator.negateChannel(Bbs2Values.toChannel(fov, "double", context)));

            return List.of(fovClip, unwrapSimpleClip(clip));
        }

        MapType angleClip = Bbs2MovementMigrator.baseClip(clip, "bbs:angle");
        MapType angle = new MapType();
        BaseType val = Bbs2Values.value(fov);

        angle.putFloat("fov", val != null && val.isNumeric() ? val.asNumeric().floatValue() : 0F);
        angleClip.put("angle", angle);
        angleClip.putInt("active", 0);

        return List.of(angleClip, unwrapSimpleClip(clip));
    }

    private static MapType migrateShake(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:shake");

        boolean animShake = Bbs2Values.hasTrack(clip.get("shake"));
        boolean animAmount = Bbs2Values.hasTrack(clip.get("shakeAmount"));

        if (!animShake && !animAmount)
        {
            return unwrapSimpleClip(clip);
        }

        int duration = Math.max(1, clip.getInt("duration", 1));
        int startTick = clip.getInt("tick");
        int active = clip.getInt("active", 0b0011000);
        KeyframeChannel<Double> shakeCh = FsChannels.numbers(Bbs2Values.toChannel(clip.get("shake") != null ? clip.get("shake") : new DoubleType(1D), "double", context));
        KeyframeChannel<Double> amountCh = FsChannels.numbers(Bbs2Values.toChannel(clip.get("shakeAmount") != null ? clip.get("shakeAmount") : new DoubleType(0D), "double", context));
        MapType out = Bbs2MovementMigrator.baseClip(clip, "bbs:keyframe");
        String[] names = {"x", "y", "z", "yaw", "pitch", "roll", "fov"};
        MapType[] channels = new MapType[names.length];

        for (int i = 0; i < names.length; i++)
        {
            if ((active & (1 << i)) != 0)
            {
                channels[i] = FsChannels.create("double");
            }
        }

        context.baked(duration + 1);
        context.issue("approximation", "shake.animated");

        boolean yawPitchOnly = active == 0b0011000;

        for (int rel = 0; rel <= duration; rel++)
        {
            float shake = shakeCh.interpolate(rel, 1D).floatValue();
            float amount = amountCh.interpolate(rel, 0D).floatValue();
            double x = (startTick + rel) / (shake == 0F ? 1D : shake);
            double sin = Math.sin(x);
            double cos = Math.cos(x);

            if (yawPitchOnly)
            {
                double swingX = sin * sin * cos * Math.cos(x / 2D) * amount;
                double swingY = cos * sin * sin * amount;

                /* Negated so 3.0 additive keyframe adds the shake offset. */
                FsChannels.sample(channels[3], rel, new DoubleType(-swingX));
                FsChannels.sample(channels[4], rel, new DoubleType(-swingY));
            }
            else
            {
                double[] vals = {sin * amount, -sin * amount, cos * amount, sin * amount, cos * amount, sin * amount, cos * amount};

                for (int i = 0; i < names.length; i++)
                {
                    if (channels[i] != null)
                    {
                        FsChannels.sample(channels[i], rel, new DoubleType(-vals[i]));
                    }
                }
            }
        }

        out.putBool("additive", true);

        for (int i = 0; i < names.length; i++)
        {
            if (channels[i] != null)
            {
                out.put(names[i], channels[i]);
            }
        }

        return out;
    }

    private static MapType migrateRemapper(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:remapper");

        if (clip.has("factor"))
        {
            clip.put("channel", Bbs2Values.toChannel(clip.get("factor"), "double", context));
            clip.remove("factor");
        }
        else if (clip.get("channel") instanceof MapType channel)
        {
            Bbs2Values.normalizeChannel(channel, context);
        }

        return clip;
    }

    private static MapType migrateCurve(MapType clip, MigrationContext context)
    {
        clip.putString("type", "bbs:curve");

        if (clip.get("curves") instanceof MapType curves)
        {
            MapType channels = clip.get("channels") instanceof MapType existing ? existing : new MapType();

            for (Map.Entry<String, BaseType> entry : curves)
            {
                MapType channel = Bbs2Values.toChannel(entry.getValue(), "double", context);

                if (channel != null)
                {
                    channels.put(entry.getKey(), channel);
                }
            }

            clip.remove("curves");
            clip.put("channels", channels);
        }

        return clip;
    }

    private static MapType unwrapSimpleClip(MapType clip)
    {
        for (String key : new ArrayList<>(clip.keys()))
        {
            BaseType raw = clip.get(key);

            if (Bbs2Values.isAnimated(raw))
            {
                BaseType val = Bbs2Values.value(raw);

                if (val != null)
                {
                    clip.put(key, val.copy());
                }
                else
                {
                    clip.remove(key);
                }
            }
        }

        return clip;
    }

    private static String shortType(String type)
    {
        return type.startsWith("bbs:") ? type.substring(4) : type;
    }

    private record ClipGroup(int layer, List<MapType> clips)
    {}
}

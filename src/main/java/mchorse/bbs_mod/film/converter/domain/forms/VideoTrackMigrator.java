package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.KeyframeChannelMigrator;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.DoubleKeyframeFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/** Adapts video property paths and compensates the legacy accumulated pause clock. */
public final class VideoTrackMigrator
{
    private static final int MAX_SAMPLES = 20000;

    public static void migrate(MapType properties, MapType root, MigrationContext context)
    {
        TreeSet<String> prefixes = new TreeSet<>();
        for (String key : properties.keys()) prefixes.add(key.substring(0, key.lastIndexOf('/') + 1));
        String path = context.getPath();
        for (String prefix : prefixes)
        {
            MapType owner = FormMigrator.owner(root, prefix);
            if (!VideoFormMigrator.isVideo(owner)) continue;
            context.path(path + ".properties." + prefix);
            if (properties.has(prefix + "paused") || properties.has(prefix + "offset")) compensate(properties, owner, prefix, context);
            else if (owner.has("video_offset") && properties.has(prefix + "time"))
            {
                context.issue("channel_collision", prefix + "video_offset");
                properties.remove(prefix + "time");
            }
            else move(properties, prefix, "time", "video_offset", "float", owner.getInt("offset"), context);
            move(properties, prefix, "video", "texture", "link", 0D, context);
            move(properties, prefix, "speed", "playback_speed", "float", 0D, context);
            move(properties, prefix, "paused", "playing", "boolean", 0D, context);
            properties.remove(prefix + "offset");
            if (properties.has(prefix + "resolution"))
            {
                context.issue("archived_field", "resolution");
                properties.remove(prefix + "resolution");
            }
        }
        context.path(path);
    }

    private static void move(MapType properties, String prefix, String source, String target, String type, double offset, MigrationContext context)
    {
        if (!properties.has(prefix + source)) return;
        if (properties.has(prefix + target)) context.issue("channel_collision", prefix + target);
        else
        {
            MapType channel = KeyframeChannelMigrator.channel(properties.get(prefix + source), type, 1D);
            for (BaseType data : channel.getList("keyframes"))
            {
                MapType key = data.asMap();
                if (source.equals("paused")) key.putBool("value", !key.getBool("value"));
                if (source.equals("time")) key.putDouble("value", Math.max(0D, key.getDouble("value")) + offset);
            }
            properties.put(prefix + target, channel);
        }
        properties.remove(prefix + source);
    }

    private static void compensate(MapType properties, MapType owner, String prefix, MigrationContext context)
    {
        if (properties.has(prefix + "video_offset") || owner.has("video_offset"))
        {
            context.issue("channel_collision", prefix + "video_offset");
            properties.remove(prefix + "time");
            return;
        }
        List<MapType> pauses = keys(properties.get(prefix + "paused"));
        if (pauses.isEmpty() && !properties.has(prefix + "offset"))
        {
            move(properties, prefix, "time", "video_offset", "float", owner.getInt("offset"), context);
            return;
        }
        KeyframeChannel<Double> time = numeric(properties.get(prefix + "time"));
        KeyframeChannel<Double> speed = numeric(properties.get(prefix + "speed"));
        KeyframeChannel<Double> offset = numeric(properties.get(prefix + "offset"));
        TreeSet<Double> ticks = new TreeSet<>();
        ticks.add(0D);
        for (String field : List.of("paused", "time", "speed", "offset"))
        {
            for (MapType key : keys(properties.get(prefix + field)))
            {
                double tick = key.getDouble("tick");
                if (Double.isFinite(tick) && tick >= 0D) ticks.add(tick);
            }
        }
        double end = ticks.last();
        if (end <= MAX_SAMPLES)
        {
            for (double tick = 1D; tick < end; tick++) ticks.add(tick);
        }
        else context.issue("range_clamped", "video.pause_samples");
        ListType output = new ListType();
        for (double tick : ticks)
        {
            double rate = Math.max(0.01D, speed.interpolate((float) tick, (double) owner.getFloat("speed", 1F)));
            double scrub = Math.max(0D, Math.round(time.interpolate((float) tick, (double) owner.getInt("time"))));
            double active = activeTicks(pauses, tick, owner.getBool("paused"));
            double value = scrub + Math.round(offset.interpolate((float) tick, (double) owner.getInt("offset"))) + (long) (active * rate);
            if (!pausedAt(pauses, tick, owner.getBool("paused"))) value -= tick * rate;
            MapType key = new MapType();
            key.putDouble("tick", tick);
            key.putDouble("value", value);
            /* Compensation jumps with playing; never smear the jump into the prior frame. */
            key.putString("interp", "constant");
            output.add(key);
        }
        MapType channel = new MapType();
        channel.putString("type", "float");
        channel.put("keyframes", output);
        properties.put(prefix + "video_offset", channel);
        properties.remove(prefix + "time");
        context.issue("approximation", "video.pause_clock");
    }

    private static List<MapType> keys(BaseType data)
    {
        List<MapType> result = new ArrayList<>();
        if (data == null) return result;
        for (BaseType key : KeyframeChannelMigrator.channel(data, "", 1D).getList("keyframes"))
        {
            if (key instanceof MapType map) result.add(map);
        }
        result.sort(Comparator.comparingDouble(key -> key.getDouble("tick")));
        return result;
    }

    private static KeyframeChannel<Double> numeric(BaseType data)
    {
        KeyframeChannel<Double> result = new KeyframeChannel<>("", new DoubleKeyframeFactory());
        for (MapType key : keys(data))
        {
            int index = result.insert(key.getFloat("tick"), key.getDouble("value"));
            result.get(index).fromData(key.copy());
        }
        return result;
    }

    private static boolean pausedAt(List<MapType> keys, double tick, boolean fallback)
    {
        if (keys.isEmpty()) return fallback;
        boolean paused = keys.getFirst().getBool("value");
        for (MapType key : keys)
        {
            if (key.getDouble("tick") > tick) break;
            paused = key.getBool("value");
        }
        return paused;
    }

    private static long activeTicks(List<MapType> keys, double tick, boolean fallback)
    {
        boolean paused = pausedAt(keys, 0D, fallback);
        double previous = 0D;
        double active = 0D;
        for (MapType key : keys)
        {
            double next = key.getDouble("tick");
            if (next <= 0D) continue;
            if (next > tick) break;
            if (!paused) active += next - previous;
            paused = key.getBool("value");
            previous = next;
        }
        if (!paused) active += tick - previous;
        return Math.max(0L, Math.round(active));
    }

    private VideoTrackMigrator()
    {}
}

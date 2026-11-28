package mchorse.bbs_mod.film.converter.domain.forms;

import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.replays.LegacyValueTimeline;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Combines independent legacy surface tracks without changing unrelated form properties. */
public final class SurfaceTrackMigrator
{
    private static final int MAX_SAMPLES = 20000;

    public static void migrate(MapType properties, MapType form, MigrationContext context)
    {
        TreeSet<String> prefixes = new TreeSet<>();
        for (String key : properties.keys())
        {
            int index = key.lastIndexOf('/');
            if (SurfaceEffectsMigrator.FIELDS.contains(key.substring(index + 1))) prefixes.add(key.substring(0, index + 1));
        }
        for (String prefix : prefixes)
        {
            String path = context.getPath();
            context.path(path + ".properties." + prefix + "color_effects");
            MapType owner = FormMigrator.owner(form, prefix);
            String target = prefix + "color_effects";
            if (!owner.getString("id").equals("bbs:model") && !owner.getString("id").equals("model"))
            {
                context.issue("unsupported_type", target);
                context.path(path);
                continue;
            }
            if (properties.has(target))
            {
                context.issue("channel_collision", target);
                context.path(path);
                continue;
            }
            Map<String, LegacyValueTimeline> tracks = new LinkedHashMap<>();
            for (String field : SurfaceEffectsMigrator.FIELDS)
            {
                if (properties.has(prefix + field)) tracks.put(field, new LegacyValueTimeline(properties.get(prefix + field), field));
            }
            MapType channel = combine(tracks, owner, context);
            properties.put(target, channel);
            for (String field : tracks.keySet()) properties.remove(prefix + field);
            context.path(path);
        }
    }

    private static MapType combine(Map<String, LegacyValueTimeline> tracks, MapType baseline, MigrationContext context)
    {
        List<MapType> template = tracks.values().iterator().next().keys();
        boolean aligned = !template.isEmpty();
        for (LegacyValueTimeline track : tracks.values()) aligned &= sameClock(template, track.keys());
        TreeSet<Double> times = new TreeSet<>();
        for (LegacyValueTimeline track : tracks.values())
        {
            for (MapType key : track.keys())
            {
                times.add(key.getDouble("tick"));
                if (key.getBool("spectrum")) context.issue("approximation", "color_effects.spectrum");
                if (key.has("ly_m") || key.has("ry_m")) context.issue("approximation", "color_effects.handles");
            }
        }
        if (!aligned && !times.isEmpty())
        {
            context.issue("approximation", "color_effects.timeline");
            double first = times.first(), last = times.last();
            if (last - first <= MAX_SAMPLES)
            {
                for (double tick = Math.ceil(first); tick < last; tick += 1D) times.add(tick);
            }
            else context.issue("range_clamped", "color_effects.samples");
        }
        ListType keys = new ListType();
        int index = 0;
        for (double tick : times)
        {
            MapType legacy = baseline.copy().asMap();
            for (Map.Entry<String, LegacyValueTimeline> track : tracks.entrySet()) legacy.put(track.getKey(), track.getValue().sample(tick, baseline.get(track.getKey())));
            MapType key = aligned ? template.get(index).copy().asMap() : new MapType();
            key.putDouble("tick", tick);
            key.put("value", SurfaceEffectsMigrator.effects(legacy, context));
            if (!aligned) key.putString("interp", "linear");
            keys.add(key);
            index++;
        }
        MapType result = new MapType();
        result.putString("type", "color_effects");
        result.put("keyframes", keys);
        return result;
    }

    private static boolean sameClock(List<MapType> a, List<MapType> b)
    {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++)
        {
            MapType am = a.get(i).copy().asMap(), bm = b.get(i).copy().asMap();
            am.remove("value");
            bm.remove("value");
            if (!am.equals(bm)) return false;
        }
        return true;
    }

    private SurfaceTrackMigrator()
    {}
}

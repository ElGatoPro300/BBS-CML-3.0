package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.DoubleType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsKeyframeBaker;
import mchorse.bbs_mod.film.converter.domain.tracks.FsLoops;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Expands BBS 2 {@code sections} (named-channel loops, with optional per-pass accumulation) into explicit keyframes on the
 * converted replay's {@code keyframes} and {@code properties} channels.
 */
public final class Bbs2Sections
{
    private static final double TOO_MANY = 1.0E+6D;

    private Bbs2Sections()
    {}

    /** Applies all sections of a replay to its already-migrated {@code keyframes} and {@code properties} maps. */
    public static void apply(ListType sections, MapType keyframes, MapType properties, MigrationContext context)
    {
        if (sections == null || sections.isEmpty())
        {
            return;
        }

        boolean applied = false;

        for (BaseType entry : sections)
        {
            if (!(entry instanceof MapType section))
            {
                continue;
            }

            float start = section.getFloat("start");
            float sourceEnd = section.has("source_end") ? section.getFloat("source_end") : section.getFloat("sourceEnd");
            float end = section.getFloat("end");
            boolean accumulate = section.getBool("accumulate");

            if (sourceEnd <= start || end <= sourceEnd)
            {
                continue;
            }

            List<String> targets = readTargets(section);

            for (String target : targets)
            {
                MapType channel = findChannel(target, keyframes, properties);

                if (channel == null || channel.getList("keyframes").isEmpty())
                {
                    continue;
                }

                if (accumulate)
                {
                    expandAccumulating(channel, start, sourceEnd, end, context);
                }
                else
                {
                    expandPlain(channel, start, sourceEnd, end, context);
                }

                applied = true;
            }
        }

        if (applied)
        {
            context.issue("approximation", "sections");
        }
    }

    private static List<String> readTargets(MapType section)
    {
        List<String> targets = new ArrayList<>();

        if (section.get("channels") instanceof ListType list)
        {
            for (BaseType item : list)
            {
                if (item.isString() && !item.asString().isEmpty())
                {
                    targets.add(item.asString());
                }
            }
        }

        return targets;
    }

    /** Resolves a BBS 2 section channel name against either replay {@code keyframes} or mapped {@code properties}. */
    private static MapType findChannel(String name, MapType keyframes, MapType properties)
    {
        if (keyframes != null && keyframes.get(name) instanceof MapType channel)
        {
            return channel;
        }

        if (properties != null)
        {
            if (properties.get(name) instanceof MapType channel)
            {
                return channel;
            }

            String mapped = Bbs2TrackPaths.mapSimplePath(name);

            if (mapped != null && properties.get(mapped) instanceof MapType channel)
            {
                return channel;
            }
        }

        return null;
    }

    private static void expandPlain(MapType channel, float start, float sourceEnd, float end, MigrationContext context)
    {
        ListType loops = new ListType();
        MapType loop = new MapType();

        loop.putFloat("start", start);
        loop.putFloat("source_end", sourceEnd);
        loop.putFloat("end", end);
        loops.add(loop);

        channel.put("loops", loops);
        FsLoops.expand(channel, context);
        FsKeyframeBaker.bake(channel, context);
    }

    /**
     * Expands an accumulating section: each pass {@code p >= 1} shifts every keyframe by {@code p * (lastValue - firstValue)}
     * so each repetition starts where the previous one ended.
     */
    private static void expandAccumulating(MapType channel, float start, float sourceEnd, float end, MigrationContext context)
    {
        List<MapType> keys = new ArrayList<>();

        for (BaseType entry : channel.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                keys.add(key);
            }
        }

        keys.sort(Comparator.comparingDouble((k) -> k.getFloat("tick")));

        List<MapType> before = new ArrayList<>();
        List<MapType> source = new ArrayList<>();
        List<MapType> after = new ArrayList<>();

        for (MapType key : keys)
        {
            float tick = key.getFloat("tick");

            if (tick < start)
            {
                before.add(key);
            }
            else if (tick <= sourceEnd)
            {
                source.add(key);
            }
            else
            {
                after.add(key);
            }
        }

        if (source.isEmpty())
        {
            return;
        }

        float period = sourceEnd - start;
        float limit = after.isEmpty() ? end : Math.min(end, after.get(0).getFloat("tick"));
        BaseType firstVal = source.get(0).get("value");
        BaseType lastVal = source.get(source.size() - 1).get("value");
        ListType out = new ListType();

        before.forEach(out::add);
        source.forEach(out::add);

        int estimated = (int) Math.min(TOO_MANY, ((double) limit - start) / period * source.size());

        context.baked(estimated);

        for (int pass = 1; start + pass * period < limit; pass++)
        {
            float offset = pass * period;

            for (int i = 0; i < source.size(); i++)
            {
                float tick = source.get(i).getFloat("tick") + offset;

                if (tick > limit)
                {
                    break;
                }

                /* Avoid duplicate keyframe at the exact seam when pass starts at the previous pass's end tick. */
                if (i == 0 && !out.isEmpty() && Math.abs(out.getMap(out.size() - 1).getFloat("tick") - tick) < 1.0E-4F)
                {
                    continue;
                }

                MapType copy = source.get(i).copy().asMap();

                copy.putFloat("tick", tick);
                copy.put("value", addDelta(copy.get("value"), firstVal, lastVal, pass));
                out.add(copy);
            }
        }

        after.forEach(out::add);
        channel.put("keyframes", out);
    }

    private static BaseType addDelta(BaseType value, BaseType first, BaseType last, int pass)
    {
        if (value == null || first == null || last == null)
        {
            return value;
        }

        if (value.isNumeric() && first.isNumeric() && last.isNumeric())
        {
            double delta = last.asNumeric().doubleValue() - first.asNumeric().doubleValue();
            double shifted = value.asNumeric().doubleValue() + delta * pass;

            return new DoubleType(shifted);
        }

        if (value instanceof MapType map && first instanceof MapType fMap && last instanceof MapType lMap)
        {
            MapType copy = map.copy().asMap();

            shiftVec3Field(copy, fMap, lMap, "t", pass);
            shiftVec3Field(copy, fMap, lMap, "r", pass);

            return copy;
        }

        return value;
    }

    private static void shiftVec3Field(MapType target, MapType first, MapType last, String field, int pass)
    {
        ListType ft = first.getList(field);
        ListType lt = last.getList(field);

        if (ft.size() < 3 || lt.size() < 3)
        {
            return;
        }

        ListType cur = target.getList(field);
        ListType out = new ListType();

        for (int i = 0; i < 3; i++)
        {
            float base = i < cur.size() ? cur.getFloat(i) : 0F;
            float delta = lt.getFloat(i) - ft.getFloat(i);

            out.addFloat(base + delta * pass);
        }

        target.put(field, out);
    }
}

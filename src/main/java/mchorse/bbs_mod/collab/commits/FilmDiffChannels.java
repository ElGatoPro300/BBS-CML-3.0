package mchorse.bbs_mod.collab.commits;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Pure domain helpers for channel/keyframe diffing, range calculation, and value descriptions.
 *
 * <p>Adapted from Together Link, Copyright (c) 2026 yizhenlingfeng, MIT; see licenses/Together-Link.md.</p>
 */
public final class FilmDiffChannels
{
    public static final String KEYFRAMES = "keyframes";

    public static void diffChannels(MapType before, MapType after, MapType out, int[] counter)
    {
        for (String key : union(before, after))
        {
            MapType a = before.getMap(key, null);
            MapType b = after.getMap(key, null);
            boolean isChannel = (a != null && a.has(KEYFRAMES)) || (b != null && b.has(KEYFRAMES));

            if (!isChannel)
            {
                continue;
            }

            MapType result = diffChannel(a, b, counter);

            if (result != null)
            {
                out.put(key, result);
            }
        }
    }

    public static MapType diffChannel(MapType before, MapType after, int[] counter)
    {
        TreeMap<Float, MapType> oldKeys = keyframesByTick(before);
        TreeMap<Float, MapType> newKeys = keyframesByTick(after);
        int added = 0;
        int removed = 0;
        int modified = 0;
        float from = Float.POSITIVE_INFINITY;
        float to = Float.NEGATIVE_INFINITY;

        for (Map.Entry<Float, MapType> entry : newKeys.entrySet())
        {
            MapType old = oldKeys.get(entry.getKey());

            if (old == null)
            {
                added += 1;
                from = Math.min(from, entry.getKey());
                to = Math.max(to, entry.getKey());
            }
            else if (!Objects.equals(old, entry.getValue()))
            {
                modified += 1;
                from = Math.min(from, entry.getKey());
                to = Math.max(to, entry.getKey());
            }
        }

        for (Float tick : oldKeys.keySet())
        {
            if (!newKeys.containsKey(tick))
            {
                removed += 1;
                from = Math.min(from, tick);
                to = Math.max(to, tick);
            }
        }

        if (added == 0 && removed == 0 && modified == 0)
        {
            return null;
        }

        counter[0] += added;
        counter[1] += removed;
        counter[2] += modified;

        if (added > 0)
        {
            counter[3] += 1;
        }

        MapType out = new MapType();

        out.putInt("added", added);
        out.putInt("removed", removed);
        out.putInt("modified", modified);
        out.putFloat("from", from == Float.POSITIVE_INFINITY ? 0F : from);
        out.putFloat("to", to == Float.NEGATIVE_INFINITY ? 0F : to);

        if (before != null && after != null && !before.getString("type").equals(after.getString("type")))
        {
            out.putString("type_before", before.getString("type"));
            out.putString("type_after", after.getString("type"));
        }

        return out;
    }

    public static float rangeFrom(MapType channels)
    {
        float min = Float.POSITIVE_INFINITY;

        for (String key : channels.keys())
        {
            MapType map = channels.getMap(key, null);

            min = Math.min(min, map == null ? 0F : map.getFloat("from"));
        }

        return min == Float.POSITIVE_INFINITY ? 0F : min;
    }

    public static float rangeTo(MapType channels)
    {
        float max = Float.NEGATIVE_INFINITY;

        for (String key : channels.keys())
        {
            MapType map = channels.getMap(key, null);

            max = Math.max(max, map == null ? 0F : map.getFloat("to"));
        }

        return max == Float.NEGATIVE_INFINITY ? 0F : max;
    }

    public static List<String> union(MapType a, MapType b)
    {
        List<String> keys = new ArrayList<>();

        for (String key : a.keys())
        {
            keys.add(key);
        }

        for (String key : b.keys())
        {
            if (!keys.contains(key))
            {
                keys.add(key);
            }
        }

        return keys;
    }

    public static float duration(ListType clips)
    {
        float max = 0F;

        for (BaseType entry : clips)
        {
            if (!entry.isMap())
            {
                continue;
            }

            MapType clip = entry.asMap();

            max = Math.max(max, clip.getFloat("tick") + clip.getFloat("duration"));
        }

        return max;
    }

    public static void count(MapType stats, String group, String action)
    {
        MapType map = stats.getMap(group, null);

        if (map == null)
        {
            map = new MapType();
            stats.put(group, map);
        }

        map.putInt(action, map.getInt(action) + 1);
    }

    public static void putCounter(MapType out, int[] counter)
    {
        out.putInt("added", counter[0]);
        out.putInt("removed", counter[1]);
        out.putInt("modified", counter[2]);
    }

    public static String describe(BaseType value)
    {
        if (value == null)
        {
            return "";
        }

        if (value.isString())
        {
            String s = value.asString();

            if (s.startsWith("data:image/"))
            {
                return "[image]";
            }

            return s.length() > 64 ? s.substring(0, 61) + "..." : s;
        }

        if (value.isNumeric())
        {
            double number = value.asNumeric().doubleValue();

            if (number == Math.rint(number) && !Double.isInfinite(number) && Math.abs(number) < 1.0E7D)
            {
                return String.valueOf((long) number);
            }

            return String.valueOf((float) number);
        }

        String rendered = value.toString();

        return rendered.length() > 80 ? rendered.substring(0, 77) + "..." : rendered;
    }

    private static TreeMap<Float, MapType> keyframesByTick(MapType channel)
    {
        TreeMap<Float, MapType> map = new TreeMap<>();

        if (channel == null)
        {
            return map;
        }

        for (BaseType entry : channel.getList(KEYFRAMES))
        {
            if (!entry.isMap())
            {
                continue;
            }

            MapType keyframe = entry.asMap();

            map.put(keyframe.getFloat("tick"), keyframe);
        }

        return map;
    }

    private FilmDiffChannels()
    {}
}

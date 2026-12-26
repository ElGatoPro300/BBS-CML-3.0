package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts BBS 2 replay visibility ranges ({@code enabled_start}, {@code enabled_end}, {@code camera_clips}) into a 3.0
 * {@code visible} track on the form and trims action clips outside the active intervals (Q3).
 */
public final class Bbs2Visibility
{
    private Bbs2Visibility()
    {}

    /** Migrates visibility fields on {@code replay}, removing them and emitting a {@code visible} track when restricted. */
    public static void apply(MapType replay, MapType properties, ListType sourceCamera, MigrationContext context)
    {
        boolean hasStart = replay.has("enabled_start") && replay.getInt("enabled_start") > 0;
        boolean hasEnd = replay.has("enabled_end") && replay.getInt("enabled_end") > 0;
        ListType linked = replay.getList("camera_clips");
        boolean hasLinks = !linked.isEmpty();

        int start = replay.getInt("enabled_start");
        int end = replay.getInt("enabled_end");

        replay.remove("enabled_start");
        replay.remove("enabled_end");
        replay.remove("camera_clips");

        if (!hasStart && !hasEnd && !hasLinks)
        {
            return;
        }

        List<int[]> intervals = new ArrayList<>();

        if (hasLinks)
        {
            intervals.addAll(resolveCameraIntervals(linked, sourceCamera));
        }

        if (hasStart || hasEnd)
        {
            int rangeStart = Math.max(0, start);
            int rangeEnd = hasEnd ? end : Integer.MAX_VALUE;

            if (rangeEnd > rangeStart)
            {
                if (intervals.isEmpty())
                {
                    intervals.add(new int[] {rangeStart, rangeEnd});
                }
                else
                {
                    intervals = intersect(intervals, rangeStart, rangeEnd);
                }
            }
        }

        intervals = merge(intervals);

        if (intervals.isEmpty())
        {
            return;
        }

        MapType visible = FsChannels.create("boolean");

        if (intervals.get(0)[0] > 0)
        {
            FsChannels.hold(visible, 0F, new ByteType((byte) 0));
        }

        for (int[] interval : intervals)
        {
            FsChannels.hold(visible, interval[0], new ByteType((byte) 1));

            if (interval[1] < Integer.MAX_VALUE)
            {
                FsChannels.hold(visible, interval[1], new ByteType((byte) 0));
            }
        }

        properties.put("visible", visible);

        if (replay.get("actions") instanceof ListType actions)
        {
            replay.put("actions", cutActions(actions, intervals));
        }
    }

    private static List<int[]> resolveCameraIntervals(ListType linked, ListType sourceCamera)
    {
        Map<String, int[]> byId = new HashMap<>();

        if (sourceCamera != null)
        {
            for (int i = 0; i < sourceCamera.size(); i++)
            {
                if (!(sourceCamera.get(i) instanceof MapType clip))
                {
                    continue;
                }

                int tick = clip.getInt("tick");
                int duration = Math.max(1, clip.getInt("duration"));
                int[] range = new int[] {tick, tick + duration};
                String uuid = clip.getString("uuid");
                String uid = clip.getString("uid");

                if (!uuid.isEmpty())
                {
                    byId.put(uuid, range);
                }

                if (!uid.isEmpty())
                {
                    byId.put(uid, range);
                }
            }
        }

        List<int[]> result = new ArrayList<>();

        for (BaseType entry : linked)
        {
            if (entry.isString())
            {
                int[] range = byId.get(entry.asString());

                if (range != null)
                {
                    result.add(new int[] {range[0], range[1]});
                }
            }
            else if (entry.isNumeric() && sourceCamera != null)
            {
                int idx = entry.asNumeric().intValue();

                if (idx >= 0 && idx < sourceCamera.size() && sourceCamera.get(idx) instanceof MapType clip)
                {
                    int tick = clip.getInt("tick");
                    int duration = Math.max(1, clip.getInt("duration"));

                    result.add(new int[] {tick, tick + duration});
                }
            }
        }

        return result;
    }

    private static List<int[]> intersect(List<int[]> intervals, int start, int end)
    {
        List<int[]> result = new ArrayList<>();

        for (int[] interval : intervals)
        {
            int a = Math.max(interval[0], start);
            int b = Math.min(interval[1], end);

            if (b > a)
            {
                result.add(new int[] {a, b});
            }
        }

        return result;
    }

    private static List<int[]> merge(List<int[]> intervals)
    {
        if (intervals.size() <= 1)
        {
            return intervals;
        }

        intervals.sort(Comparator.comparingInt((a) -> a[0]));

        List<int[]> merged = new ArrayList<>();

        for (int[] cur : intervals)
        {
            if (merged.isEmpty() || cur[0] > merged.get(merged.size() - 1)[1])
            {
                merged.add(new int[] {cur[0], cur[1]});
            }
            else
            {
                merged.get(merged.size() - 1)[1] = Math.max(merged.get(merged.size() - 1)[1], cur[1]);
            }
        }

        return merged;
    }

    private static ListType cutActions(ListType actions, List<int[]> intervals)
    {
        ListType result = new ListType();

        for (BaseType entry : actions)
        {
            if (!(entry instanceof MapType action))
            {
                continue;
            }

            int tick = action.getInt("tick");
            int duration = Math.max(1, action.getInt("duration", 1));
            int end = tick + duration;

            for (int[] interval : intervals)
            {
                int a = Math.max(tick, interval[0]);
                int b = Math.min(end, interval[1]);

                if (b > a)
                {
                    MapType trimmed = action.copy().asMap();

                    trimmed.putInt("tick", a);

                    if (trimmed.has("duration"))
                    {
                        trimmed.putInt("duration", b - a);
                    }

                    result.add(trimmed);
                }
            }
        }

        return result;
    }
}

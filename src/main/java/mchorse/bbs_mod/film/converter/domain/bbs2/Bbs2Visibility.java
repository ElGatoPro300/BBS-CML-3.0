package mchorse.bbs_mod.film.converter.domain.bbs2;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.ByteType;
import mchorse.bbs_mod.data.types.ListType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.film.converter.domain.model.MigrationContext;
import mchorse.bbs_mod.film.converter.domain.tracks.FsChannels;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/**
 * When a replay of BBS 2 is in the film: during some clips of the camera or, without any, during a range of ticks. In 3.0 that is a
 * track of the visibility of its form, and the actions outside of it are taken out.
 */
public final class Bbs2Visibility
{
    private static final String VISIBLE = "visible";

    /**
     * @param replay     the replay to change
     * @param properties the tracks of its form in 3.0
     * @param form       the form before the conversion
     * @param camera     the camera clips of BBS 2
     */
    public static void apply(MapType replay, MapType properties, MapType form, ListType camera, MigrationContext context)
    {
        ListType clips = replay.getList("camera_clips");
        int start = replay.getInt("enabled_start");
        int end = replay.getInt("enabled_end");
        List<int[]> ranges = new ArrayList<>();

        replay.remove("enabled_start");
        replay.remove("enabled_end");
        replay.remove("camera_clips");

        if (!clips.isEmpty())
        {
            ranges = clipRanges(clips, camera, context);
        }
        else if (start == 0 && end == 0)
        {
            return;
        }
        else if (end > start)
        {
            ranges.add(new int[] {start, end});
        }

        /* Never in the film: it stays as it is, but turned off */
        if (ranges.isEmpty())
        {
            replay.putBool("enabled", false);

            return;
        }

        if (replay.getInt("looping") > 0)
        {
            context.issue("approximation", "visibility.looping");
        }
        else if (replay.get("actions") instanceof ListType actions)
        {
            replay.put("actions", cutActions(actions, ranges));
        }

        properties.put(VISIBLE, track(ranges, properties.getMap(VISIBLE), form));
    }

    private static List<int[]> clipRanges(ListType ids, ListType camera, MigrationContext context)
    {
        List<int[]> ranges = new ArrayList<>();

        for (BaseType id : ids)
        {
            boolean found = false;

            for (BaseType entry : camera)
            {
                if (id.isString() && entry instanceof MapType clip && clip.getString("uuid").equals(id.asString()))
                {
                    ranges.add(new int[] {clip.getInt("tick"), clip.getInt("tick") + Bbs2Clips.duration(clip)});
                    found = true;
                }
            }

            if (!found)
            {
                context.issue("missing_target", "camera_clips");
            }
        }

        return merge(ranges);
    }

    private static List<int[]> merge(List<int[]> ranges)
    {
        List<int[]> merged = new ArrayList<>();

        ranges.sort(Comparator.comparingInt((range) -> range[0]));

        for (int[] range : ranges)
        {
            int[] last = merged.isEmpty() ? null : merged.get(merged.size() - 1);

            if (last == null || range[0] > last[1])
            {
                merged.add(range);
            }
            else
            {
                last[1] = Math.max(last[1], range[1]);
            }
        }

        return merged;
    }

    /** Visible only where the form was visible already. */
    private static MapType track(List<int[]> ranges, MapType existing, MapType form)
    {
        KeyframeChannel<Boolean> channel = FsChannels.read(existing, KeyframeFactories.BOOLEAN);
        boolean still = Bbs2Values.number(Bbs2Values.first(form.get(VISIBLE)), 1D) != 0D;
        TreeSet<Float> ticks = new TreeSet<>();
        MapType track = FsChannels.create("boolean");

        ticks.add(0F);

        for (int[] range : ranges)
        {
            ticks.add((float) range[0]);
            ticks.add((float) range[1]);
        }

        for (BaseType entry : existing.getList("keyframes"))
        {
            if (entry instanceof MapType key)
            {
                ticks.add(key.getFloat("tick"));
            }
        }

        for (float tick : ticks)
        {
            boolean inside = ranges.stream().anyMatch((range) -> tick >= range[0] && tick < range[1]);
            boolean visible = channel.isEmpty() ? still : channel.interpolate(tick, still);

            FsChannels.hold(track, tick, new ByteType((byte) (inside && visible ? 1 : 0)));
        }

        return track;
    }

    private static ListType cutActions(ListType actions, List<int[]> ranges)
    {
        ListType result = new ListType();

        for (BaseType entry : actions)
        {
            if (!(entry instanceof MapType action))
            {
                result.add(entry);

                continue;
            }

            int tick = action.getInt("tick");
            int end = tick + Bbs2Clips.duration(action);
            int frequency = action.getInt("frequency");
            boolean copied = false;

            for (int[] range : ranges)
            {
                if (frequency <= 0)
                {
                    /* It happens once, at its first tick */
                    if (tick >= range[0] && tick < range[1])
                    {
                        result.add(action);
                    }

                    continue;
                }

                int from = tick;

                /* The times it repeats are counted from its start */
                while (from < range[0])
                {
                    from += frequency;
                }

                int to = Math.min(end, range[1]);

                if (to > from)
                {
                    MapType cut = action.copy().asMap();

                    if (copied)
                    {
                        cut.remove("uuid");
                    }

                    copied = true;
                    cut.putInt("tick", from);
                    cut.putInt("duration", to - from);
                    result.add(cut);
                }
            }
        }

        return result;
    }

    private Bbs2Visibility()
    {}
}

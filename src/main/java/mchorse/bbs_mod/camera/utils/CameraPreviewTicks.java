package mchorse.bbs_mod.camera.utils;

import mchorse.bbs_mod.camera.clips.overwrite.DollyClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Finds the ticks of the camera positions that come next in a film, which the viewport shows as
 * upcoming camera previews: the next camera clips when no camera clip is playing, the next
 * keyframes of a keyframe clip, the next points of a path clip, and the next camera clips after
 * the end of any other camera clip.
 */
public final class CameraPreviewTicks
{
    private CameraPreviewTicks()
    {}

    public static List<Integer> next(Clips clips, int tick, int duration, int maxCount)
    {
        if (clips == null || maxCount <= 0)
        {
            return List.of();
        }

        Clip active = findActive(clips, tick);

        if (active == null)
        {
            return nextClips(clips, Math.max(0, tick + 1), tick, duration, maxCount);
        }

        if (active instanceof KeyframeClip keyframeClip)
        {
            return nextKeyframes(keyframeClip, tick, maxCount);
        }

        if (active instanceof PathClip pathClip)
        {
            return nextPathPoints(pathClip, tick, maxCount);
        }

        return nextClips(clips, active.tick.get() + active.duration.get(), tick, duration, maxCount);
    }

    private static List<Integer> nextClips(Clips clips, int searchStart, int tick, int duration, int maxCount)
    {
        List<Integer> output = new ArrayList<>();
        int durationCap = Math.max(0, duration - 1);

        while (output.size() < maxCount)
        {
            Clip next = findNextAfter(clips, searchStart);

            if (next == null)
            {
                break;
            }

            int nextTick = Math.max(0, Math.min(next.tick.get(), durationCap));

            if (nextTick != tick)
            {
                output.add(nextTick);
            }

            searchStart = next.tick.get() + 1;
        }

        return output;
    }

    private static List<Integer> nextKeyframes(KeyframeClip clip, int tick, int maxCount)
    {
        TreeSet<Integer> ticks = new TreeSet<>();
        int relative = Math.max(0, tick - clip.tick.get());

        for (KeyframeChannel<Double> channel : clip.channels)
        {
            for (Keyframe<Double> keyframe : channel.getKeyframes())
            {
                int keyframeTick = Math.round(keyframe.getTick());

                if (keyframeTick > relative && clip.tick.get() + keyframeTick != tick)
                {
                    ticks.add(clip.tick.get() + keyframeTick);
                }
            }
        }

        return first(ticks, maxCount);
    }

    private static List<Integer> nextPathPoints(PathClip clip, int tick, int maxCount)
    {
        int points = clip.size();
        List<Integer> output = new ArrayList<>();

        if (points <= 1)
        {
            return output;
        }

        int localTick = Math.max(0, tick - clip.tick.get());
        float progress = MathUtils.clamp(localTick / (float) Math.max(1, clip.duration.get()), 0F, 1F);
        int current = Math.min(points - 1, (int) Math.floor(progress * (points - 1)));
        int last = Math.min(points - 1, current + maxCount);

        for (int point = current + 1; point <= last; point++)
        {
            int pointTick = clip.tick.get() + clip.getTickForPoint(point);

            if (pointTick != tick && !output.contains(pointTick))
            {
                output.add(pointTick);
            }
        }

        return output;
    }

    private static List<Integer> first(TreeSet<Integer> ticks, int maxCount)
    {
        List<Integer> output = new ArrayList<>();

        for (int value : ticks)
        {
            if (output.size() >= maxCount)
            {
                break;
            }

            output.add(value);
        }

        return output;
    }

    /** The camera clip playing at the tick; of several, the one in the highest layer. */
    public static Clip findActive(Clips clips, int tick)
    {
        Clip active = null;

        for (Clip clip : clips.getClips(tick))
        {
            if (isCameraClip(clip) && (active == null || clip.layer.get() >= active.layer.get()))
            {
                active = clip;
            }
        }

        return active;
    }

    private static Clip findNextAfter(Clips clips, int tick)
    {
        Clip next = null;

        for (Clip clip : clips.get())
        {
            if (isCameraClip(clip) && clip.tick.get() >= tick && (next == null || clip.tick.get() < next.tick.get()))
            {
                next = clip;
            }
        }

        return next;
    }

    private static boolean isCameraClip(Clip clip)
    {
        return clip instanceof IdleClip || clip instanceof DollyClip || clip instanceof PathClip || clip instanceof KeyframeClip;
    }
}

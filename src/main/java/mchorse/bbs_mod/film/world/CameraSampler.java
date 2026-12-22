package mchorse.bbs_mod.film.world;

import mchorse.bbs_mod.camera.clips.CameraClip;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.overwrite.DollyClip;
import mchorse.bbs_mod.camera.clips.overwrite.IdleClip;
import mchorse.bbs_mod.camera.clips.overwrite.KeyframeClip;
import mchorse.bbs_mod.camera.clips.overwrite.PathClip;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Evaluates the camera track of a film at a set of ticks with no world around: clips that follow an entity
 * (tracker, look, orbit around an entity) have nothing to follow here and keep the pose of the clips under them.
 */
public final class CameraSampler
{
    public static final int MAX_SAMPLES = 2000;

    private CameraSampler()
    {}

    /** Ticks to sample: both ends of every clip, plus one every {@code interval}; the interval grows to fit the cap. */
    public static TreeSet<Integer> ticks(Clips clips, int interval, int cap)
    {
        int duration = clips.calculateDuration();
        int step = Math.max(1, interval);

        while (true)
        {
            TreeSet<Integer> ticks = new TreeSet<>();

            for (int tick = 0; tick <= duration; tick += step)
            {
                ticks.add(tick);
            }

            for (Clip clip : clips.get())
            {
                int start = clip.tick.get();
                int end = start + clip.duration.get();

                /* The last tick a clip runs, and the one a cut lands on */
                ticks.add(start);
                ticks.add(Math.max(start, end - 1));
            }

            if (ticks.size() <= cap)
            {
                return ticks;
            }

            step *= 2;
        }
    }

    public static List<CameraSample> sample(Clips clips, int interval)
    {
        CameraClipContext context = new CameraClipContext();
        List<CameraSample> samples = new ArrayList<>();

        context.clips = clips;

        for (int tick : ticks(clips, interval, MAX_SAMPLES))
        {
            Position position = new Position();
            boolean posed = false;

            context.clipData.clear();
            context.setup(tick, 0F);

            for (Clip clip : clips.getClips(tick))
            {
                posed |= isPoseClip(clip);
                context.apply(clip, position);
            }

            if (posed && finite(position))
            {
                samples.add(new CameraSample(tick, position.point.x, position.point.y, position.point.z,
                    position.angle.yaw, position.angle.pitch, position.angle.roll, position.angle.fov));
            }
        }

        context.runtimeData.clear();

        return samples;
    }

    /** Whether the clip sets the pose, as opposed to the effects, HUD and audio clips that share the track. */
    private static boolean isPoseClip(Clip clip)
    {
        return clip instanceof CameraClip && clip.enabled.get()
            && (clip instanceof IdleClip || clip instanceof DollyClip || clip instanceof KeyframeClip || clip instanceof PathClip);
    }

    private static boolean finite(Position position)
    {
        return Double.isFinite(position.point.x) && Double.isFinite(position.point.y) && Double.isFinite(position.point.z)
            && Float.isFinite(position.angle.yaw) && Float.isFinite(position.angle.pitch) && Float.isFinite(position.angle.fov)
            && position.angle.fov > 1F && position.angle.fov < 179F;
    }
}

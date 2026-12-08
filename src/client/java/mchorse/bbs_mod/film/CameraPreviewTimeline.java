package mchorse.bbs_mod.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.camera.utils.CameraPreviewTicks;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;

import net.minecraft.client.render.Camera;
import net.minecraft.client.util.math.MatrixStack;

import java.util.List;

/**
 * The camera of the film and the cameras that come next, drawn in the world: the current one in
 * white, the next one in green and the rest in orange, each a bit more transparent than the last.
 */
public final class CameraPreviewTimeline
{
    private CameraPreviewTimeline()
    {}

    public static void render(Clips clips, int tick, float transition, int duration, Position current, Camera camera, MatrixStack stack)
    {
        int futureCount = Math.max(1, BBSSettings.recordingCameraPreviewFutureCount.get());
        List<Integer> nextTicks = CameraPreviewTicks.next(clips, tick, duration, futureCount);

        Recorder.renderCameraPreview(current, camera, stack, 1F, 1F, 1F, 0.9F, true);

        for (int i = 0; i < nextTicks.size(); i++)
        {
            Position next = new Position();

            if (!sample(clips, nextTicks.get(i), 0F, next))
            {
                continue;
            }

            float alpha = Math.max(0.28F, 0.78F - i * 0.2F);

            if (i == 0)
            {
                Recorder.renderCameraPreview(next, camera, stack, 0.2F, 1F, 0.2F, alpha, false);
            }
            else
            {
                Recorder.renderCameraPreview(next, camera, stack, 1F, 0.6F, 0.08F, alpha, false);
            }
        }
    }

    /** The camera the clips give at a tick; false when no clip plays there. */
    public static boolean sample(Clips clips, int tick, float transition, Position output)
    {
        if (clips == null)
        {
            return false;
        }

        CameraClipContext context = new CameraClipContext();
        boolean hasClip = false;

        context.clips = clips;
        context.clipData.clear();
        context.setup(tick, transition);
        output.point.set(0, 0, 0);
        output.angle.set(0, 0, 0, 70);

        for (Clip clip : clips.getClips(tick))
        {
            context.apply(clip, output);
            hasClip = true;
        }

        context.currentLayer = 0;

        return hasClip;
    }
}

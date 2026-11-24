package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.utils.VideoRecorder;

import net.minecraft.util.Util;

/**
 * The real clock for the effects that move with it (the Glint that is not deterministic, the rainbows of the outlines with the
 * frame clock off), with one difference while a video is exported: the effect must move as the video shows it. The export renders
 * each frame as slowly or as fast as the scene takes, so the real clock advances by the time of the render and not by the time of
 * one frame of the video; the game tick and the time of Iris are already replaced by the clock of the video while recording, and
 * this one is too: it advances exactly one frame of the video for each recorded frame, whatever the render took, and frames that
 * are held (the motion blur renders some twice) do not advance it. A recording always starts from zero, so an export is the same
 * every time. Outside a recording it is the real clock.
 */
public final class RenderClock
{
    private RenderClock()
    {}

    /**
     * @param frames    the frames recorded so far
     * @param frameRate the frames per second of the video, with the motion blur factor
     * @return the time of the video at that frame, in milliseconds; 0 for a frame rate that is not positive
     */
    public static long videoMs(int frames, int frameRate)
    {
        return frameRate > 0 ? Math.round(frames * 1000D / frameRate) : 0L;
    }

    /** @return the clock the effects read, in milliseconds: the real one, or the one of the video while recording */
    public static long measuringTimeMs()
    {
        VideoRecorder recorder = BBSModClient.getVideoRecorder();

        if (recorder != null && recorder.isRecording())
        {
            return videoMs(recorder.getCounter(), BBSRendering.getVideoFrameRate());
        }

        return Util.getMeasuringTimeMs();
    }
}

package mchorse.bbs_mod.api.client.editor;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.api.Experimental;
import mchorse.bbs_mod.api.client.editor.FilmEditorException.Reason;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmRecorder;
import mchorse.bbs_mod.utils.FFMpegUtils;

import java.io.File;

/**
 * Records the open film as a video, with the video settings of the user. Like {@link FilmEditorApi}, it belongs to the
 * client thread and refuses with a {@link FilmEditorException}.
 */
@Experimental
public final class FilmExportApi
{
    /** The replays and their assets need a moment, as in the render queue */
    private static final long WARMUP_MS = 3000L;

    /**
     * Starts the video. It begins some frames later: until then {@link #getProgress()} is still idle.
     *
     * @param onFinish called on the client thread when the video reaches its end; not when it is cancelled
     */
    public static void start(Runnable onFinish)
    {
        UIFilmPanel panel = FilmEditorApi.requireShowing();
        int duration = panel.getData().camera.calculateDuration();

        FilmEditorApi.requireIdle(panel);

        if (BBSModClient.getVideoRecorder().isFinalizing())
        {
            throw new FilmEditorException(Reason.BUSY, "The last video is still being written");
        }

        if (duration <= 0)
        {
            throw new IllegalArgumentException("The film has no camera clips, so there is nothing to record");
        }

        if (!FFMpegUtils.checkFFMPEG())
        {
            throw new FilmEditorException(Reason.NOT_SET_UP, "FFmpeg does not run with the path of the video settings: the user has to fix it there");
        }

        if (panel.isRunning())
        {
            panel.togglePlayback();
        }

        UIFilmPanel.applyExportSizeToBBS();
        BBSRendering.scheduleAfterNextExportFrame(() ->
        {
            if (panel.getData() == null || panel.recorder.isExporting())
            {
                return;
            }

            panel.recorder.onFinish = onFinish;
            panel.recorder.warmupMs = WARMUP_MS;
            panel.recorder.startRecording(duration, BBSRendering.getTexture().id, BBSRendering.getVideoWidth(), BBSRendering.getVideoHeight());
        });
    }

    public static Progress getProgress()
    {
        FilmEditorApi.requireThread();

        UIFilmPanel panel = FilmEditorApi.findPanel();

        if (BBSModClient.getVideoRecorder().isFinalizing())
        {
            return new Progress(State.WRITING, 0, 0, 0);
        }

        if (panel == null || !panel.recorder.isExporting())
        {
            return new Progress(State.IDLE, 0, 0, 0);
        }

        UIFilmRecorder recorder = panel.recorder;

        return new Progress(recorder.isPreparing() ? State.PREPARING : State.RECORDING, panel.getCursor(), recorder.getStart(), recorder.getEnd());
    }

    /** Stops the video that is being recorded, if there is one. What was recorded stays in the folder. */
    public static void cancel()
    {
        FilmEditorApi.requireThread();

        UIFilmPanel panel = FilmEditorApi.findPanel();

        if (panel != null && panel.recorder.isExporting())
        {
            panel.recorder.cancel();
        }
    }

    public static File getFolder()
    {
        return BBSRendering.getVideoFolder();
    }

    private FilmExportApi()
    {}

    public enum State
    {
        IDLE,
        /** Waiting for the replays to load */
        PREPARING,
        RECORDING,
        /** All was recorded and the encoder is ending the file */
        WRITING
    }

    /** @param tick the tick of the film that is being recorded, from start to end */
    public record Progress(State state, int tick, int start, int end)
    {}
}

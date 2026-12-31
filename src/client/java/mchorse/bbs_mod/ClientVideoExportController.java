package mchorse.bbs_mod;

import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.WorldExportWindowSession;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.util.Window;

/**
 * Coordinates world video recording, delayed export warmup, window resizing,
 * and play-film-and-record sessions for {@link BBSModClient}.
 */
final class ClientVideoExportController
{
    private String playFilmAndRecordFilmId;
    private PendingVideoExportState pendingVideoExportState = PendingVideoExportState.NONE;
    private long pendingVideoExportStartAtMs;
    private int pendingVideoExportWidth;
    private int pendingVideoExportHeight;
    private final WorldExportWindowSession worldExportWindowSession = new WorldExportWindowSession();

    boolean isVideoExportDelayPending()
    {
        return this.pendingVideoExportState != PendingVideoExportState.NONE;
    }

    long getVideoExportDelayRemainingMs()
    {
        if (!this.isVideoExportDelayPending())
        {
            return 0L;
        }

        return Math.max(0L, this.pendingVideoExportStartAtMs - System.currentTimeMillis());
    }

    void tick(Films films, VideoRecorder videoRecorder)
    {
        if (this.playFilmAndRecordFilmId != null && this.hasPendingPlayFilmAndRecord() && !films.has(this.playFilmAndRecordFilmId))
        {
            this.stopVideoRecording(videoRecorder);
            this.clearPlayFilmAndRecordSessionState(films);
        }

        this.updatePendingVideoRecording(films, videoRecorder);

        if (this.playFilmAndRecordFilmId != null && !videoRecorder.isRecording() && !this.hasPendingPlayFilmAndRecord())
        {
            this.worldExportWindowSession.restore();
            this.clearPlayFilmAndRecordSessionState(films);
        }
    }

    void onDisconnect(VideoRecorder videoRecorder)
    {
        this.stopVideoRecording(videoRecorder);
        this.playFilmAndRecordFilmId = null;
    }

    void keyRecordVideo(MinecraftClient mc, Films films, VideoRecorder videoRecorder)
    {
        if (this.isVideoExportDelayPending())
        {
            if (this.hasPendingPlayFilmAndRecord() || this.playFilmAndRecordFilmId != null)
            {
                this.stopPlayFilmAndRecordSession(true, films, videoRecorder);
            }
            else
            {
                this.stopVideoRecording(videoRecorder);
            }

            return;
        }

        if (videoRecorder.isRecording())
        {
            this.stopVideoRecording(videoRecorder);

            return;
        }

        if (videoRecorder.isFinalizing())
        {
            return;
        }

        Window window = mc.getWindow();
        VideoSize videoSize = this.getWorldExportVideoSize(window);

        this.applyWorldExportWindowSize(videoSize);
        this.startVideoRecording(videoSize.width, videoSize.height, false, videoRecorder);
    }

    void keyPlayFilmAndRecord(Films films, VideoRecorder videoRecorder)
    {
        if (BBSModClient.getDashboardIfCreated() == null)
        {
            return;
        }

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);

        if (panel.getData() == null)
        {
            return;
        }

        Film film = panel.getData();
        boolean sameComboSession = film.getId().equals(this.playFilmAndRecordFilmId);

        if (sameComboSession && (videoRecorder.isRecording() || this.hasPendingPlayFilmAndRecord()))
        {
            this.stopPlayFilmAndRecordSession(true, films, videoRecorder);

            return;
        }

        if (videoRecorder.isRecording() || videoRecorder.isFinalizing() || this.isVideoExportDelayPending() || this.playFilmAndRecordFilmId != null)
        {
            return;
        }

        Window window = MinecraftClient.getInstance().getWindow();
        VideoSize videoSize = this.getWorldExportVideoSize(window);

        this.playFilmAndRecordFilmId = film.getId();

        this.applyWorldExportWindowSize(videoSize);
        this.startVideoRecording(videoSize.width, videoSize.height, true, videoRecorder);

        Films.playFilm(film.getId(), false);
        films.setStopVideoRecordingWhenFilmFinished(film.getId());
    }

    void stopVideoRecording(VideoRecorder videoRecorder)
    {
        this.clearPendingVideoRecording();

        if (videoRecorder != null && videoRecorder.isRecording())
        {
            videoRecorder.stopRecording();

            if (BBSModClient.getDashboard() != null)
            {
                BBSModClient.getDashboard().getEasterEggs().onVideoExported();
            }
        }

        if (videoRecorder != null)
        {
            /* It can be given up before the video starts */
            videoRecorder.getPanorama().close();
        }

        BBSRendering.setCustomSize(false, 0, 0);
        this.worldExportWindowSession.restore();
    }

    private boolean startVideoRecording(int width, int height, boolean playFilmAndRecord, VideoRecorder videoRecorder)
    {
        float delaySeconds = Math.max(0F, BBSSettings.videoSettings.delay.get());
        long delayMs = (long) (delaySeconds * 1000F);

        videoRecorder.preparePanorama(BBSSettings.videoSettings.width.get());

        if (delayMs <= 0L && videoRecorder.isPanoramaReady())
        {
            videoRecorder.startRecording(this.playFilmAndRecordFilmId, null, BBSRendering.getTexture().id, width, height);
            BBSRendering.setCustomSize(videoRecorder.isRecording(), width, height);

            return false;
        }

        this.clearPendingVideoRecording();

        this.pendingVideoExportState = playFilmAndRecord ? PendingVideoExportState.FILM_WAIT_FIRST_TICK : PendingVideoExportState.VIDEO_DELAY;
        this.pendingVideoExportStartAtMs = System.currentTimeMillis() + delayMs;
        this.pendingVideoExportWidth = width;
        this.pendingVideoExportHeight = height;

        BBSRendering.setCustomSize(true, width, height);

        return true;
    }

    private void updatePendingVideoRecording(Films films, VideoRecorder videoRecorder)
    {
        if (!this.isVideoExportDelayPending())
        {
            return;
        }

        if (this.pendingVideoExportState == PendingVideoExportState.FILM_WAIT_FIRST_TICK)
        {
            if (!this.pausePlayFilmAndRecordAfterFirstTick(films))
            {
                return;
            }

            this.pendingVideoExportState = PendingVideoExportState.FILM_DELAY_PAUSED;
        }

        if (System.currentTimeMillis() < this.pendingVideoExportStartAtMs || !videoRecorder.isPanoramaReady())
        {
            return;
        }

        int width = this.pendingVideoExportWidth;
        int height = this.pendingVideoExportHeight;
        PendingVideoExportState previousState = this.pendingVideoExportState;

        this.clearPendingVideoRecording();

        if (previousState == PendingVideoExportState.FILM_DELAY_PAUSED)
        {
            this.resumePlayFilmAndRecordAfterDelay(films);
        }

        videoRecorder.startRecording(this.playFilmAndRecordFilmId, null, BBSRendering.getTexture().id, width, height);
        BBSRendering.setCustomSize(videoRecorder.isRecording(), width, height);
    }

    private boolean pausePlayFilmAndRecordAfterFirstTick(Films films)
    {
        if (this.playFilmAndRecordFilmId == null)
        {
            return true;
        }

        BaseFilmController controller = films.getController(this.playFilmAndRecordFilmId);

        if (controller == null || controller.getTick() < 1)
        {
            return false;
        }

        if (!controller.paused)
        {
            controller.togglePause();
        }

        if (ClientNetwork.isIsBBSModOnServer())
        {
            ClientNetwork.sendActionState(this.playFilmAndRecordFilmId, ActionState.PAUSE, controller.getTick());
        }

        return true;
    }

    private void resumePlayFilmAndRecordAfterDelay(Films films)
    {
        if (this.playFilmAndRecordFilmId == null)
        {
            return;
        }

        BaseFilmController controller = films.getController(this.playFilmAndRecordFilmId);
        int tick = 0;

        if (controller != null)
        {
            tick = Math.max(controller.getTick(), 0);

            if (controller.paused)
            {
                controller.togglePause();
            }
        }

        if (ClientNetwork.isIsBBSModOnServer())
        {
            ClientNetwork.sendActionState(this.playFilmAndRecordFilmId, ActionState.PLAY, tick);
        }
    }

    private int getEvenVideoDimension(int value)
    {
        value = Math.max(value, 2);

        return value % 2 == 0 ? value : value - 1;
    }

    private VideoSize getWorldExportVideoSize(Window window)
    {
        if (BBSSettings.worldExportResizeWindow.get())
        {
            int width = this.getEvenVideoDimension(BBSSettings.videoSettings.width.get());
            int height = this.getEvenVideoDimension(BBSSettings.videoSettings.height.get());

            return new VideoSize(width, height);
        }

        int width = this.getEvenVideoDimension(window.getWidth());
        int height = this.getEvenVideoDimension(window.getHeight());

        return new VideoSize(width, height);
    }

    private void applyWorldExportWindowSize(VideoSize videoSize)
    {
        if (BBSSettings.worldExportResizeWindow.get())
        {
            this.worldExportWindowSession.begin(videoSize.width, videoSize.height);

            return;
        }

        this.worldExportWindowSession.clear();
    }

    private boolean hasPendingPlayFilmAndRecord()
    {
        return this.pendingVideoExportState == PendingVideoExportState.FILM_WAIT_FIRST_TICK
            || this.pendingVideoExportState == PendingVideoExportState.FILM_DELAY_PAUSED;
    }

    private void clearPendingVideoRecording()
    {
        this.pendingVideoExportState = PendingVideoExportState.NONE;
        this.pendingVideoExportStartAtMs = 0L;
        this.pendingVideoExportWidth = 0;
        this.pendingVideoExportHeight = 0;
    }

    private void stopPlayFilmAndRecordSession(boolean stopFilm, Films films, VideoRecorder videoRecorder)
    {
        this.stopVideoRecording(videoRecorder);

        if (stopFilm && this.playFilmAndRecordFilmId != null && films.has(this.playFilmAndRecordFilmId))
        {
            Films.playFilm(this.playFilmAndRecordFilmId, false);
        }

        this.clearPlayFilmAndRecordSessionState(films);
    }

    private void clearPlayFilmAndRecordSessionState(Films films)
    {
        films.clearStopVideoRecordingWhenFilmFinished();
        this.playFilmAndRecordFilmId = null;
    }

    private enum PendingVideoExportState
    {
        NONE,
        VIDEO_DELAY,
        FILM_WAIT_FIRST_TICK,
        FILM_DELAY_PAUSED
    }

    private static final class VideoSize
    {
        private final int width;
        private final int height;

        private VideoSize(int width, int height)
        {
            this.width = width;
            this.height = height;
        }
    }
}

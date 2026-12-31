package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.audio.AudioRenderer;
import mchorse.bbs_mod.camera.clips.misc.AudioClip;
import mchorse.bbs_mod.camera.utils.TimeUtils;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.UIUtils;
import mchorse.bbs_mod.utils.StringUtils;
import mchorse.bbs_mod.utils.TimeUtilsClient;
import mchorse.bbs_mod.utils.VideoRecorder;
import mchorse.bbs_mod.utils.clips.Clips;

import org.joml.Vector2i;

import java.io.File;
import java.util.List;

public class UIFilmRecorder extends UIElement
{
    public UIFilmPanel editor;

    private UIExportMovieOverlay exportOverlay = new UIExportMovieOverlay(this);
    private int start;
    private int end;

    public boolean resetReplays = true;

    /** Runs after a recording that reached its end; a manual cancel or an error drops it. */
    public Runnable onFinish;
    /** Least wait before the recording begins, so the entities and assets have time to load. */
    public long warmupMs;

    private boolean preparing;
    private long startRecordingAtMs;
    private long recordingStartTimeMs;
    private File pendingAudioFile;
    private int pendingTextureId;
    private int pendingWidth;
    private int pendingHeight;
    private boolean restorePaused;

    public UIFilmRecorder(UIFilmPanel editor)
    {
        super();

        this.editor = editor;

        this.noCulling();
    }

    public boolean isRecording()
    {
        return getRecorder().isRecording();
    }

    public boolean isExporting()
    {
        return this.preparing || this.isRecording();
    }

    public int getStart()
    {
        return this.start;
    }

    public int getEnd()
    {
        return this.end;
    }

    public int getPendingTextureId()
    {
        return this.pendingTextureId;
    }

    public int getPendingWidth()
    {
        return this.pendingWidth;
    }

    public int getPendingHeight()
    {
        return this.pendingHeight;
    }

    public boolean isPreparing()
    {
        return this.preparing;
    }

    public long getStartRecordingAtMs()
    {
        return this.startRecordingAtMs;
    }

    public long getRecordingStartTimeMs()
    {
        return this.recordingStartTimeMs;
    }

    private UIContext getUIContext()
    {
        return this.editor.getContext();
    }

    private VideoRecorder getRecorder()
    {
        return BBSModClient.getVideoRecorder();
    }

    private boolean isRunning()
    {
        return this.editor.isRunning();
    }

    public void openMovies()
    {
        UIUtils.openFolder(BBSRendering.getVideoFolder());
    }

    public void startRecording(int duration, Texture texture)
    {
        this.startRecording(duration, texture.id, texture.width, texture.height);
    }

    public void startRecording(int duration, int id, int w, int h)
    {
        VideoRecorder recorder = this.getRecorder();
        UIContext context = this.getUIContext();

        if (this.isRunning() || this.preparing || recorder.isRecording() || recorder.isFinalizing() || duration <= 0)
        {
            return;
        }

        this.restorePaused = this.editor.getController().isPaused();

        int min = this.editor.cameraEditor.clips.loopMin;
        int max = this.editor.cameraEditor.clips.loopMax;
        boolean looping = BBSSettings.editorLoop.get();

        this.start = looping && min != max ? Math.min(min, max) : 0;
        this.end = looping && min != max ? Math.max(min, max) : duration;

        this.editor.setCursor(this.start);
        this.editor.notifyServer(ActionState.RESTART);

        if (this.resetReplays)
        {
            this.editor.getController().createEntities();
        }

        context.menu.main.setEnabled(false);
        context.menu.main.setVisible(false);
        context.menu.overlay.add(this);
        this.exportOverlay.full(context.menu.overlay);
        context.menu.overlay.add(this.exportOverlay);
        context.menu.overlay.resize();

        File audioFile = null;

        try
        {
            if (BBSSettings.videoSettings.audio.get())
            {
                Clips camera = this.editor.getData().camera;
                List<AudioClip> audioClips = camera.getClips(AudioClip.class);

                String name = StringUtils.createTimestampFilename() + ".wav";
                File file = new File(BBSRendering.getVideoFolder(), name);
                Vector2i range = BBSSettings.editorLoop.get() ? this.editor.getLoopingRange() : new Vector2i();

                if (AudioRenderer.renderAudio(file, audioClips, camera.calculateDuration(), 48000, TimeUtils.toSeconds(range.x), TimeUtils.toSeconds(range.y)))
                {
                    audioFile = file;
                }
            }
        }
        catch (Exception e)
        {
            UIOverlay.addOverlay(context, new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, IKey.constant(e.getMessage())));
            this.stop();
            return;
        }

        this.pendingAudioFile = audioFile;
        this.pendingTextureId = id;
        this.pendingWidth = w;
        this.pendingHeight = h;

        float delaySeconds = Math.max(0F, BBSSettings.videoSettings.delay.get());
        long delayMs = Math.max((long) (delaySeconds * 1000F), this.warmupMs);

        recorder.preparePanorama(w);

        if (delayMs > 0 || !recorder.isPanoramaReady())
        {
            this.preparing = true;
            this.startRecordingAtMs = System.currentTimeMillis() + delayMs;
            this.editor.getController().setPaused(true);
        }
        else
        {
            this.preparing = false;
            this.startRecordingAtMs = 0L;
            this.beginRecording(context, recorder);
        }
    }

    private void beginRecording(UIContext context, VideoRecorder recorder)
    {
        if (recorder.isRecording())
        {
            return;
        }

        try
        {
            recorder.startRecording(this.editor.getData().getId(), this.pendingAudioFile, this.pendingTextureId, this.pendingWidth, this.pendingHeight);
        }
        catch (Exception e)
        {
            UIOverlay.addOverlay(context, new UIMessageOverlayPanel(UIKeys.GENERAL_ERROR, IKey.constant(e.getMessage())));
            this.stop();
            return;
        }

        if (!recorder.isRecording())
        {
            this.stop();
            return;
        }

        /* From now on it belongs to the recorder */
        this.pendingAudioFile = null;
        this.recordingStartTimeMs = System.currentTimeMillis();
        this.editor.getController().setPaused(false);

        /* The cursor reaching the end means the world already shows the time after the film: a frame
         * captured then would be an extra one, with the film's effects and shaders switched off */
        recorder.setEndCondition(() -> this.editor.getCursor() >= this.end);

        if (!this.isRunning())
        {
            this.editor.togglePlayback();
        }
    }

    /** The user gave up: whatever was queued after this recording is dropped too. */
    public void cancel()
    {
        this.stop();
    }

    /** The recording reached its end: the next one, if any, starts when the video is written. */
    private void finish()
    {
        Runnable next = this.onFinish;

        this.stop();

        if (next != null)
        {
            UIContext context = this.getUIContext();

            /* The recorder refuses another video until this one is written */
            this.getRecorder().whenFinalized(() -> context.render.postRunnable(next));
        }
    }

    public void stop()
    {
        UIContext context = this.getUIContext();

        this.onFinish = null;
        this.warmupMs = 0L;

        context.render.postRunnable(this.exportOverlay::removeFromParent);

        this.preparing = false;
        this.startRecordingAtMs = 0L;
        this.recordingStartTimeMs = 0L;

        if (this.getRecorder().isRecording())
        {
            try
            {
                this.getRecorder().stopRecording();
            }
            catch (Exception e) {}
        }

        /* It can be given up before the video starts */
        this.getRecorder().getPanorama().close();

        if (this.pendingAudioFile != null)
        {
            this.pendingAudioFile.delete();
            this.pendingAudioFile = null;
        }

        this.pendingTextureId = 0;
        this.pendingWidth = 0;
        this.pendingHeight = 0;

        this.editor.getController().setPaused(this.restorePaused);

        this.editor.restorePreviewSize();

        if (this.isRunning())
        {
            this.editor.togglePlayback();
        }

        context.menu.main.setVisible(true);
        context.menu.main.setEnabled(true);
        context.render.postRunnable(this::removeFromParent);
    }

    @Override
    public void render(UIContext context)
    {
        super.render(context);

        if (this.preparing)
        {
            if (BBSSettings.recordingOverlays.get())
            {
                long remainingMs = Math.max(0L, this.startRecordingAtMs - System.currentTimeMillis());
                int countdown = Math.max(0, (int) Math.ceil(remainingMs / 50D));
                Area previewArea = this.editor.preview.getViewport();
                int x = previewArea.x + 5;
                int y = previewArea.y + 5;

                BBSRendering.renderRecordingTimerOverlay(context.batcher, TimeUtilsClient.formatTime(countdown), x, y);
            }

            if (System.currentTimeMillis() >= this.startRecordingAtMs && this.getRecorder().isPanoramaReady())
            {
                this.preparing = false;
                this.beginRecording(context, this.getRecorder());
            }

            return;
        }

        int ticks = this.editor.getCursor();

        if (!this.isRecording())
        {
            if (this.recordingStartTimeMs > 0L)
            {
                this.finish();
            }

            return;
        }

        if (!this.isRunning() || ticks >= this.end)
        {
            this.finish();
        }
    }
}

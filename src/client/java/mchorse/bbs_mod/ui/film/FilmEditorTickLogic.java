package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.Timer;
import mchorse.bbs_mod.utils.clips.Clip;

import org.joml.Vector2i;

/**
 * Per-frame film tick: loop fixture, flight keyframe recording, and rewind-on-stop.
 */
public class FilmEditorTickLogic
{
    public interface Host
    {
        UIDashboard dashboard();

        UIClipsPanel cameraEditor();

        UIFilmController controller();

        UIFilmRecorder recorder();

        RunnerCameraController runner();

        Film data();

        Position flightPosition();

        Camera getCamera();

        boolean isRunning();

        int getCursor();

        void setCursor(int tick);

        void notifyServer(ActionState state);

        int getPovMode();

        FilmFlightLook flightLook();
    }

    private final Host host;
    private final Position lastPosition = new Position(0, 0, 0, 0, 0);
    private final Timer flightEditTime = new Timer(100);

    private boolean lastRunning;
    private long lastUpdateMs = Long.MIN_VALUE;

    public FilmEditorTickLogic(Host host)
    {
        this.host = host;
        this.flightEditTime.mark();
    }

    public Position lastFlightPosition()
    {
        return this.lastPosition;
    }

    public void markFlightEdit()
    {
        this.flightEditTime.mark();
        this.lastPosition.set(Position.ZERO);
    }

    public void setLastRunning(boolean running)
    {
        this.lastRunning = running;
    }

    public Vector2i getLoopingRange()
    {
        Clip clip = this.host.cameraEditor().getClip();
        int min = -1;
        int max = -1;

        if (clip != null)
        {
            min = clip.tick.get();
            max = min + clip.duration.get();
        }

        UIClips clips = this.host.cameraEditor().clips;

        if (clips.loopMin != clips.loopMax && clips.loopMin >= 0 && clips.loopMin < clips.loopMax)
        {
            min = clips.loopMin;
            max = clips.loopMax;
        }

        Film data = this.host.data();

        if (data != null)
        {
            max = Math.min(max, data.camera.calculateDuration());
        }

        return new Vector2i(min, max);
    }

    /**
     * Update loop / flight / rewind. Safe to call from more than one render path;
     * runs at most once per wall-clock millisecond.
     */
    public void update(UIContext context)
    {
        long now = System.currentTimeMillis();

        if (now == this.lastUpdateMs)
        {
            return;
        }

        this.lastUpdateMs = now;
        this.host.flightLook().update();

        /* Loop fixture */
        if (BBSSettings.editorLoop.get() && this.host.isRunning())
        {
            Vector2i loop = this.getLoopingRange();
            int min = loop.x;
            int max = loop.y;
            int ticks = this.host.getCursor();

            if (!this.host.recorder().isRecording() && !this.host.controller().isRecording()
                && min >= 0 && max >= 0 && min < max && (ticks >= max - 1 || ticks < min))
            {
                this.host.setCursor(min);
            }
        }

        /* Animate flight mode */
        if (this.host.dashboard().orbitUI.canControl())
        {
            this.host.dashboard().orbit.apply(this.host.flightPosition());

            /* Nothing below runs between ticks of this timer, so the camera snapshot
             * is taken here rather than every frame */
            if (this.flightEditTime.check())
            {
                Position current = new Position(this.host.getCamera());
                Clip edited = this.host.cameraEditor().getClip();

                /* Record into the selected clip only while the playhead is inside it.
                 * editClip anchors the write against the runner's snapshot of that clip,
                 * which exists only on the passes the runner applied it, so outside it
                 * the raw camera lands on the clip's anchor and the view jumps once the
                 * playhead reaches a frame the clip covers. Global clips always apply. */
                boolean records = edited != null && (edited.isInside(this.host.getCursor()) || edited.isGlobal());

                if (records && this.host.cameraEditor().filmPanel.getPanelIndex() == 0
                    && this.host.getPovMode() != UIFilmController.CAMERA_MODE_FREE
                    && !this.lastPosition.equals(current))
                {
                    this.host.cameraEditor().editClip(current);
                }

                this.lastPosition.set(current);
            }
        }
        else
        {
            this.host.dashboard().orbit.setup(this.host.getCamera());
        }

        /* Rewind playback back to 0 */
        if (this.lastRunning && !this.host.isRunning())
        {
            this.lastRunning = this.host.runner().isRunning();

            if (BBSSettings.editorRewind.get())
            {
                this.host.setCursor(0);
                this.host.notifyServer(ActionState.RESTART);
            }
        }
    }
}

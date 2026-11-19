package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.actions.ActionState;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.MorphRenderer;
import mchorse.bbs_mod.collab.coop.CoopSessionClient;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.film.utils.UIFilmUndoHandler;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * Film panel enter/leave lifecycle, flight toggle, and server action-state notify.
 *
 * <p>Dashboard {@code super.open/close/appear/disappear} stay on {@link UIFilmPanel};
 * this type owns the film-specific bodies and flight/notify helpers.</p>
 */
public class FilmLifecycleController
{
    public interface Host
    {
        UIDashboard dashboard();

        RunnerCameraController runner();

        Film data();

        UIFilmUndoHandler undoHandler();

        UIClipsPanel cameraEditor();

        UIReplaysEditor replayEditor();

        UIElement secretPlay();

        UIFilmFullscreenPlaybackBar fullscreenPlaybackBar();

        UIContext uiContext();

        CameraController cameraController();

        Position flightPosition();

        Position lastFlightPosition();

        boolean isRunning();

        int getCursor();

        void fillData();

        void applyRecordedKeyframes(Recorder recorder, Film film);

        FilmFlightLook flightLook();
    }

    private final Host host;

    public FilmLifecycleController(Host host)
    {
        this.host = host;
    }

    /**
     * Film-specific open body (call after {@code super.open()}).
     */
    public void open()
    {
        /* Keep any in-progress cooperative take running across panel re-entry unless local stop is triggered. */
        Recorder recorder = CoopSessionClient.isInSession() ? null : BBSModClient.getFilms().stopRecording();

        if (recorder == null || recorder.hasNotStarted())
        {
            this.notifyServer(ActionState.RESTART);

            return;
        }

        this.host.applyRecordedKeyframes(recorder, this.host.data());
    }

    /**
     * Film-specific appear body (call after {@code super.appear()}).
     */
    public void appear()
    {
        BBSRendering.setCustomSize(true);
        MorphRenderer.setHidePlayerForFilm(true);

        this.host.fillData();
        this.setFlight(false);
        this.host.cameraController().add(this.host.runner());

        UIContext context = this.host.uiContext();

        if (context != null)
        {
            context.menu.getRoot().add(this.host.secretPlay());
            this.host.fullscreenPlaybackBar().attachToRoot();
        }
    }

    /**
     * Film-specific close body (call after {@code super.close()}).
     * Sends {@link ActionState#STOP}; {@link #disappear()} does not.
     */
    public void close()
    {
        BBSRendering.setCustomSize(false);
        MorphRenderer.setHidePlayerForFilm(false);

        this.host.cameraEditor().embedView(null);
        this.setFlight(false);
        this.host.cameraController().remove(this.host.runner());

        this.disableContext();
        this.host.replayEditor().close();
        this.host.secretPlay().removeFromParent();
        this.host.fullscreenPlaybackBar().removeFromParent();
        this.notifyServer(ActionState.STOP);
    }

    /**
     * Film-specific disappear body (call after {@code super.disappear()}).
     * Does not notify STOP or close the replay editor.
     */
    public void disappear()
    {
        BBSRendering.setCustomSize(false);
        MorphRenderer.setHidePlayerForFilm(false);

        this.setFlight(false);
        this.host.cameraController().remove(this.host.runner());

        this.disableContext();
        this.host.secretPlay().removeFromParent();
        this.host.fullscreenPlaybackBar().removeFromParent();
    }

    public void disableContext()
    {
        this.host.runner().getContext().shutdown();
    }

    public boolean isFlying()
    {
        return this.host.dashboard().orbitUI.canControl();
    }

    public void toggleFlight()
    {
        this.setFlight(!this.isFlying());
    }

    public void setFlight(boolean flight)
    {
        if (!this.host.isRunning() || !flight)
        {
            if (!flight)
            {
                this.persistFlightFov();

                if (this.host.undoHandler() != null)
                {
                    this.host.undoHandler().getUndoManager().markLastUndoNoMerging();
                }
                else
                {
                    this.host.lastFlightPosition().set(Position.ZERO);
                }
            }
            else
            {
                this.host.lastFlightPosition().set(Position.ZERO);
            }

            this.host.runner().setManual(flight ? this.host.flightPosition() : null);
            this.host.dashboard().orbitUI.setControl(flight);
            this.host.flightLook().captureIfAvailable();
        }
    }

    public void notifyServer(ActionState state)
    {
        Film data = this.host.data();

        if (data == null || data.getEditBinding() != null || !ClientNetwork.isIsBBSModOnServer())
        {
            return;
        }

        ClientNetwork.sendActionState(data.getId(), state, this.host.getCursor());
    }

    private void persistFlightFov()
    {
        if (BBSSettings.fov != null)
        {
            BBSSettings.fov.set(this.host.flightPosition().angle.fov);
        }
    }
}

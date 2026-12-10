package mchorse.bbs_mod.film.pov;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.CameraClipContext;
import mchorse.bbs_mod.camera.clips.misc.PovCameraClip;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Films;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.controller.UIFilmController;
import mchorse.bbs_mod.utils.clips.ClipContext;

/** Immutable draw-time source. No retained active frame can leak across films or seeks. */
public record PovPlaybackFrame(Film film, Replay replay, IEntity entity, float tick, PovCameraClip clip)
{
    public static PovPlaybackFrame fromContext(ClipContext context, Film film)
    {
        if (film == null || !(context instanceof CameraClipContext camera))
        {
            return null;
        }

        PovCameraClip clip = PovCameraClip.active(film.camera, context.ticks + context.transition);
        int index = clip == null ? -1 : clip.selector.get();

        if (index < 0 || index >= film.replays.getList().size())
        {
            return null;
        }

        Replay replay = film.replays.getList().get(index);
        IEntity entity = camera.entities.get(index);

        return replay.enabled.get() && entity != null
            ? new PovPlaybackFrame(film, replay, entity,
                replay.getTick(context.ticks) + context.transition, clip) : null;
    }

    public static PovPlaybackFrame current(float transition)
    {
        if (Films.getActiveEditor() instanceof FilmEditorController editor)
        {
            UIFilmController controller = editor.controller;
            Replay replay = controller.panel.replayEditor.getReplay();

            if (controller.isControlling())
            {
                return null;
            }

            if (controller.getPovMode() == UIFilmController.CAMERA_MODE_FIRST_PERSON
                && replay != null && replay.enabled.get() && (replay.pov.enabled.get() || replay.pov.hasData() || controller.handEditor.active()))
            {
                float delta = controller.panel.getRunner().isRunning() ? transition : 0F;
                IEntity entity = controller.getCurrentEntity();

                return entity == null ? null : new PovPlaybackFrame(editor.film, replay, entity,
                    replay.getTick(controller.panel.getCursor()) + delta, null);
            }

            if (controller.getPovMode() != UIFilmController.CAMERA_MODE_CAMERA)
            {
                return null;
            }
        }

        if (BBSModClient.getCameraController().getCurrent() instanceof CameraWorkCameraController camera)
        {
            CameraClipContext context = camera.getContext();
            Film film = context.clips != null && context.clips.getParent() instanceof Film owner ? owner : null;

            return fromContext(context, film);
        }

        return null;
    }

    public boolean firstPerson()
    {
        return this.clip == null || this.clip.perspective.get() == 0;
    }

    public boolean hands()
    {
        return this.firstPerson() && (this.clip == null || this.clip.hands.get());
    }

    /** Whether the ropes of the replay that is looked through are drawn from its eyes. */
    public boolean ropes()
    {
        return this.firstPerson() && this.replay.pov.ropes.get() && (this.clip == null || this.clip.ropes.get());
    }

    public boolean hud()
    {
        return this.clip == null || this.clip.hud.get();
    }

    public boolean hides(Replay replay)
    {
        return this.replay == replay && this.firstPerson();
    }
}

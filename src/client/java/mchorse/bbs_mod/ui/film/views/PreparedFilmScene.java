package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.graphics.window.SceneRenderBackend;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.film.pov.PovHandEditScene;

import java.util.Map;

/**
 * Draws the already prepared actors; the core still owns their evaluation and timeline.
 */
public final class PreparedFilmScene
{
    private final UIFilmPanel film;
    private final FilmControllerContext prepared = new FilmControllerContext();

    public PreparedFilmScene(UIFilmPanel film)
    {
        this.film = film;
    }

    public void render(SceneContext context)
    {
        FilmEditorController controller = this.film.getController().editorController;

        if (controller == null || this.film.getData() == null)
        {
            return;
        }

        RenderBackend.enableDepthTest();
        PovHandEditScene hands = controller.controller.handEditor.secondaryScene();

        for (Map.Entry<Integer, IEntity> entry : controller.getEntities().entrySet())
        {
            Replay replay = controller.film.replays.getList().get(entry.getKey());
            if (hands != null && hands.frame().hides(replay))
            {
                continue;
            }
            IEntity entity = entry.getValue();

            if (!replay.actor.get() && controller.canUpdate(entry.getKey(), replay, entity, BaseFilmController.UpdateMode.RENDER))
            {
                /* Without the tick nothing that depends on the time is drawn: the copies of a trail, the motion and the groups */
                FilmSceneAdapter.setupFilm(this.prepared, controller, entity, replay, context)
                    .animationTick(replay.getTick(controller.getTick()))
                    .shadow(replay.shadow.get(), replay)
                    .nameTag(replay.nameTag.get()).relative(replay.isCameraRelative());
                this.prepared.transition = controller.getTransition(entity, SceneRenderBackend.delta(context));
                BaseFilmController.renderEntity(this.prepared);
            }
        }
    }
}

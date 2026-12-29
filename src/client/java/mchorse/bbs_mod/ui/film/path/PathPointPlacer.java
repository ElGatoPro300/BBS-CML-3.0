package mchorse.bbs_mod.ui.film.path;

import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.GroupApplication;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.ReplayViewportInput;
import mchorse.bbs_mod.ui.film.toolbar.modes.ViewportPointInteraction;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

import java.util.function.Consumer;

/** Adds points to a path where the world is clicked, one after another until it is cancelled. */
public final class PathPointPlacer
{
    private PathPointPlacer()
    {}

    /** @param action takes each point in the space of the path */
    public static void start(UIFilmPanel panel, String formPath, Consumer<Vector3f> action)
    {
        Replay replay = panel.replayEditor.getReplay();

        panel.preview.getInteractions().enter(new ViewportPointInteraction(UIKeys.FORMS_PATH_CLICK_HINT, panel.preview::getViewport,
            (context) -> ReplayViewportInput.traceWorld(panel, context, panel.preview.getViewport()), (point) ->
        {
            Vector3f place = panel.replayEditor.getReplay() == replay ? toPath(panel, replay, formPath, point) : null;

            if (place != null)
            {
                action.accept(place);
                start(panel, formPath, action);
            }
        }));
    }

    /** Where a point of the world is for a path, or null when the path is not in the scene. */
    private static Vector3f toPath(UIFilmPanel panel, Replay replay, String formPath, Vector3d point)
    {
        IEntity entity = panel.getController().getCurrentEntity();
        Form form = entity == null ? null : entity.getForm();

        if (form == null)
        {
            return null;
        }

        Matrix4f still = BaseFilmController.getMatrixForRenderWithRotation(entity, point.x, point.y, point.z, 0F);
        Matrix4f held = BaseFilmController.getTotalMatrix(panel.getController().getEntities(), form.getHold(), still, point.x, point.y, point.z, 0F, 0).a;
        Matrix4f path = FormUtilsClient.collectMatrices(form, entity, 0F).get(formPath).matrix();

        if (path == null)
        {
            return null;
        }

        Matrix4f place = new Matrix4f(held == null ? still : held);
        Matrix4f group = GroupApplication.transform(replay, replay.getTick(panel.getCursor()));

        if (group != null)
        {
            place.mul(group);
        }

        /* The matrices are measured from the point, so it is their origin */
        return place.mul(path).invert().transformPosition(new Vector3f());
    }
}

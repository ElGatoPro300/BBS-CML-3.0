package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;

/** Adapts prepared film entities and picking to native world render contexts. */
public final class FilmSceneAdapter
{
    public static FilmControllerContext setupFilm(
        FilmControllerContext target,
        FilmEditorController controller,
        IEntity entity,
        Replay replay,
        SceneContext context)
    {
        return target.setup(controller.getEntities(), entity, replay, context);
    }

    public static void pickingContext(ViewPickingController picker, SceneContext context)
    {
        picker.setWorldRenderContext(context);
    }

    /** Draws what the mouse can pick in a view, which has its own camera. */
    public static void renderPicking(ViewPickingController picker, SceneContext context, Camera camera, UIContext ui)
    {
        context.matrixStack().pushPose();

        try
        {
            context.matrixStack().setIdentity();
            MatrixStackUtils.multiply(context.matrixStack(), camera.view);
            RenderBackend.projection(camera.projection, true);
            picker.renderObjects(context, ui, true);
        }
        finally
        {
            context.matrixStack().popPose();
        }
    }

    private FilmSceneAdapter()
    {}
}

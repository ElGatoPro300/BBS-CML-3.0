package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;
import mchorse.bbs_mod.ui.framework.UIContext;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;

/** Adapts prepared film entities and picking to native world render contexts. */
public final class FilmSceneAdapter
{
    public static SceneContext wrap(Object context)
    {
        return SceneViewContext.wrap((LevelRenderContext) context);
    }

    public static FilmControllerContext setupFilm(
        FilmControllerContext target,
        FilmEditorController controller,
        IEntity entity,
        Replay replay,
        SceneContext context)
    {
        return target.setup(controller.getEntities(), entity, replay, (LevelRenderContext) context.nativeContext());
    }

    public static void pickingContext(ViewPickingController picker, SceneContext context)
    {
        picker.setLevelRenderContext((LevelRenderContext) context.nativeContext());
    }

    public static void renderPicking(ViewPickingController picker, SceneContext context, UIContext ui, boolean objects)
    {
        picker.renderObjects((LevelRenderContext) context.nativeContext(), ui, objects);
    }

    private FilmSceneAdapter()
    {}
}

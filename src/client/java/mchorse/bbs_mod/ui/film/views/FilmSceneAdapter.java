package mchorse.bbs_mod.ui.film.views;

import mchorse.bbs_mod.film.FilmControllerContext;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.controller.FilmEditorController;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

/** Adapts prepared film entities and picking to native world render contexts. */
public final class FilmSceneAdapter
{
    public static SceneContext wrap(Object context)
    {
        return SceneViewContext.wrap((AbstractLevelRenderContext) context);
    }

    public static FilmControllerContext setupFilm(
        FilmControllerContext target,
        FilmEditorController controller,
        IEntity entity,
        Replay replay,
        SceneContext context)
    {
        return target.setup(controller.getEntities(), entity, replay, (AbstractLevelRenderContext) context.nativeContext());
    }

    public static void pickingContext(ViewPickingController picker, SceneContext context)
    {
        picker.setLevelRenderContext((AbstractLevelRenderContext) context.nativeContext());
    }

    private FilmSceneAdapter()
    {}
}

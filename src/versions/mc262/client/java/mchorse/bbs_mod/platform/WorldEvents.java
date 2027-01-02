package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.DeferredWorldDraws;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.views.SceneViewContext;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import java.util.function.Consumer;

/** When the mod draws in the world. */
public final class WorldEvents
{
    private WorldEvents()
    {}

    /** What the mod itself draws, before and after the entities of the game. */
    public static void register()
    {
        LevelRenderEvents.AFTER_OPAQUE_TERRAIN.register((context) ->
        {
            if (!BBSRendering.isIrisShadersEnabled())
            {
                BBSRendering.onBeforeEntities();
            }
        });

        LevelRenderEvents.AFTER_SOLID_FEATURES.register((context) ->
        {
            DeferredWorldDraws.flush();
            BBSRendering.renderCoolStuff(context);

            ChromaSkyRenderer.renderBillboard();
        });
    }

    /** Over what the world has. */
    public static void last(Consumer<SceneContext> listener)
    {
        LevelRenderEvents.AFTER_SOLID_FEATURES.register((context) -> listener.accept(SceneViewContext.wrap(context)));
    }

    /** Each time the world has been drawn. */
    public static void drawn(Runnable listener)
    {
        LevelRenderEvents.END_MAIN.register((context) -> listener.run());
    }

    /** Tells the addons that the forms of a film were drawn. */
    public static void filmDrawn(BaseFilmController controller, SceneContext context)
    {
        FilmEvents.RENDER_AFTER.invoker().onFilmRender(controller, (LevelRenderContext) context.nativeContext());
    }
}

package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.graphics.window.SceneContext;
import mchorse.bbs_mod.ui.film.views.SceneViewContext;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import java.util.function.Consumer;

/** When the mod draws in the world. */
public final class WorldEvents
{
    private WorldEvents()
    {}

    /** What the mod itself draws, before and after the entities of the game. */
    public static void register()
    {
        WorldRenderEvents.BEFORE_ENTITIES.register((context) ->
        {
            if (!BBSRendering.isIrisShadersEnabled())
            {
                BBSRendering.onBeforeEntities();
            }
        });

        WorldRenderEvents.AFTER_ENTITIES.register((context) ->
        {
            if (!BBSRendering.isIrisShadersEnabled())
            {
                BBSRendering.renderCoolStuff(context);
            }

            ChromaSkyRenderer.renderBillboard();
        });
    }

    /** Over what the world has. */
    public static void last(Consumer<SceneContext> listener)
    {
        WorldRenderEvents.LAST.register((context) -> listener.accept(SceneViewContext.wrap(context)));
    }

    /** Each time the world has been drawn. */
    public static void drawn(Runnable listener)
    {
        WorldRenderEvents.LAST.register((context) -> listener.run());
    }

    /** Tells the addons that the forms of a film were drawn. */
    public static void filmDrawn(BaseFilmController controller, SceneContext context)
    {
        FilmEvents.RENDER_AFTER.invoker().onFilmRender(controller, (WorldRenderContext) context.nativeContext());
    }
}

package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.api.client.events.FilmEvents;
import mchorse.bbs_mod.client.render.SolidFeaturesStage;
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

    /** What the mod itself draws after the entities of the game: before them, in this version the game has its pass open. */
    public static void register()
    {
        /* Called with the main pass open: WorldRendererMixin draws it once the pass is closed */
        LevelRenderEvents.AFTER_SOLID_FEATURES.register(SolidFeaturesStage::capture);
    }

    /** Over what the world has. */
    public static void last(Consumer<SceneContext> listener)
    {
        LevelRenderEvents.END_MAIN.register((context) -> listener.accept(SceneViewContext.wrap(context)));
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

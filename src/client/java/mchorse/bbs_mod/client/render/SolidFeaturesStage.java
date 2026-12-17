package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.renderer.ChromaSkyRenderer;
import mchorse.bbs_mod.forms.renderers.fluid.FluidDrawQueue;

import net.fabricmc.fabric.api.client.rendering.v1.level.AbstractLevelRenderContext;

/**
 * Runs BBS world rendering between the solid and translucent halves of the level's main pass.
 *
 * <p>Since 26.3 solid and classic translucent geometry share one open render pass, and the
 * command encoder rejects new passes, buffer uploads, copies and clears while it is open.
 * Fabric's after-solid-features event fires inside that pass, so it only captures the
 * context; the level mixin closes the pass, calls {@link #run()} and reopens an equivalent
 * pass for translucency (with order independent transparency the pass is already closed).</p>
 */
public final class SolidFeaturesStage
{
    private static AbstractLevelRenderContext pending;

    /** Called from inside the main pass; drawing is deferred to {@link #run()}. */
    public static void capture(AbstractLevelRenderContext context)
    {
        pending = context;
    }

    public static boolean hasPending()
    {
        return pending != null;
    }

    /** Draws the captured stage; must be called while no render pass is open. */
    public static void run()
    {
        AbstractLevelRenderContext context = pending;

        if (context == null)
        {
            return;
        }

        pending = null;

        if (BBSRendering.isIrisShadowPass())
        {
            DeferredWorldDraws.flush();
            BBSRendering.renderCoolStuff(context);
            ChromaSkyRenderer.renderBillboard();

            return;
        }

        BBSRendering.onBeforeEntities();

        /* Keep one FluidDrawQueue open across both model-block draws and film replays so translucent fluids draw last, sorted back-to-front. */
        try (FluidDrawQueue.Scope fluidScope = BBSModClient.getFluidDraws().open())
        {
            DeferredWorldDraws.flush();
            BBSRendering.renderCoolStuff(context);
            ChromaSkyRenderer.renderBillboard();
            fluidScope.flush();
        }
    }

    /** Drops a stage an interrupted frame never ran. */
    public static void reset()
    {
        pending = null;
    }

    private SolidFeaturesStage()
    {}
}

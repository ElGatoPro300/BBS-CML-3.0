package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.rendering.soft.SoftBatch;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

import java.util.List;

/**
 * Decides when and where the queued soft draws are replayed, the only place
 * that knows the three targets:
 * <ul>
 *     <li>Iris: right after translucent terrain (the pack already composed fluids and clouds);</li>
 *     <li>vanilla Fancy: after clouds and weather, on the main framebuffer;</li>
 *     <li>vanilla Fabulous: after translucent terrain into the translucent framebuffer, before the
 *     transparency combine, with the leftovers on the main framebuffer. Soft through soft can look
 *     washed there; that limit is accepted.</li>
 * </ul>
 * Whatever is still queued at the end of the frame is flushed as a safety net.
 */
public class SoftFlushScheduler
{
    private final SoftDrawQueue queue;
    private final SoftEntryRunner runner;

    public SoftFlushScheduler(SoftDrawQueue queue, SoftEntryRunner runner)
    {
        this.queue = queue;
        this.runner = runner;
    }

    /** Hooks the world render events. Call once at client setup. */
    public void register()
    {
        WorldRenderEvents.AFTER_TRANSLUCENT.register((context) -> this.onAfterTranslucentTerrain());
        WorldRenderEvents.LAST.register((context) -> this.onAfterClouds());
    }

    public void onWorldRenderBegin()
    {
        this.queue.beginFrame();
    }

    public void onWorldRenderEnd()
    {
        this.flush(null);
    }

    private void onAfterTranslucentTerrain()
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            this.flush(null);
        }
        else if (MinecraftClient.isFabulousGraphicsOrBetter())
        {
            this.flush(this.translucentTarget());
        }
    }

    private void onAfterClouds()
    {
        if (!BBSRendering.isIrisShadersEnabled())
        {
            this.flush(MinecraftClient.getInstance().getFramebuffer());
        }
    }

    private Framebuffer translucentTarget()
    {
        MinecraftClient mc = MinecraftClient.getInstance();

        return mc.worldRenderer == null ? null : mc.worldRenderer.getTranslucentFramebuffer();
    }

    /** @param target the framebuffer to draw into, or {@code null} to keep the one that is bound */
    private void flush(Framebuffer target)
    {
        if (this.queue.isEmpty() || this.queue.isFlushing())
        {
            return;
        }

        if (target != null)
        {
            target.beginWrite(false);
        }

        List<SoftBatch.Entry<SoftDrawEntry>> entries = this.queue.beginFlush();

        try
        {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            for (SoftBatch.Entry<SoftDrawEntry> entry : entries)
            {
                this.runner.run(entry.spec(), entry.payload());
            }
        }
        finally
        {
            this.queue.endFlush();
            /* A soft flush must not leave depth writes or colour masks dirty for later world draws. */
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }
}

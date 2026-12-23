package mchorse.bbs_mod.client.rendering.soft;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineGroupShells;
import mchorse.bbs_mod.rendering.soft.SoftBatch;

import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.GameRenderer;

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
    private final SoftDrawQueue postComposite;
    private final SoftEntryRunner runner;
    private final PostCompositeDepth depth;

    public SoftFlushScheduler(SoftDrawQueue queue, SoftDrawQueue postComposite, SoftEntryRunner runner, PostCompositeDepth depth)
    {
        this.queue = queue;
        this.postComposite = postComposite;
        this.runner = runner;
        this.depth = depth;
    }

    /** Hooks the world render events. Call once at client setup. */
    public void register()
    {
        WorldRenderEvents.AFTER_TRANSLUCENT.register((context) -> this.onAfterTranslucentTerrain());
        WorldRenderEvents.LAST.register((context) -> this.onAfterClouds());
    }

    /** Draws the soft draws queued while a framebuffer form filled its buffer, back to front, into the buffer that is bound. */
    public void flushNested()
    {
        this.flush(null);
    }

    public void onWorldRenderBegin()
    {
        this.queue.beginFrame();
        this.postComposite.beginFrame();
        OutlineGroupShells.beginFrame();
    }

    public void onWorldRenderEnd()
    {
        this.flush(null);
        this.flushPostComposite();
    }

    /** Called right before the hand is rendered: with Iris the pack has composed the frame by now. */
    public void onBeforeHand()
    {
        if (BBSRendering.isIrisShadersEnabled())
        {
            this.flushPostComposite();
        }
    }

    /**
     * Draws the no shading queue into the framebuffer the pack composed: first the scene depth is put back
     * (unless the developer setting turns it off, or it cannot be restored, and then the draws go without
     * a depth test), then the entries run back to front like the soft ones.
     */
    private void flushPostComposite()
    {
        if (this.postComposite.isEmpty() || this.postComposite.isFlushing())
        {
            return;
        }

        Framebuffer target = MinecraftClient.getInstance().getFramebuffer();
        boolean useDepth = BBSSettings.postCompositeDepth == null || BBSSettings.postCompositeDepth.get();

        target.beginWrite(false);

        boolean opaque = false;
        boolean depthTest = useDepth && this.depth.restoreInto(target, opaque);
        List<SoftBatch.Entry<SoftDrawEntry>> entries = this.postComposite.beginFlush();
        int next = 0;

        try
        {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            while (next < entries.size())
            {
                SoftBatch.Entry<SoftDrawEntry> entry = entries.get(next);

                next += 1;

                /* An entry that asks for the opaque depth (the picture of a framebuffer form with No shading) gets it put in the target; the next entry that does not ask gets the live one back */
                if (entry.spec().opaqueDepth() != opaque)
                {
                    opaque = entry.spec().opaqueDepth();
                    depthTest = useDepth && this.depth.restoreInto(target, opaque);
                }

                this.runner.run(entry.spec(), entry.payload(), depthTest);
            }
        }
        finally
        {
            while (next < entries.size())
            {
                entries.get(next).payload().release();
                next += 1;
            }

            this.postComposite.endFlush();
            this.releaseLightmap();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }

    /** The entries enable the lightmap and the overlay for their draw; the live pipeline switches them off after it, and so does a flush. */
    private void releaseLightmap()
    {
        GameRenderer gameRenderer = MinecraftClient.getInstance().gameRenderer;

        if (gameRenderer != null)
        {
            gameRenderer.getLightmapTextureManager().disable();
            gameRenderer.getOverlayTexture().teardownOverlayColor();
        }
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
        int next = 0;

        try
        {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();

            while (next < entries.size())
            {
                SoftBatch.Entry<SoftDrawEntry> entry = entries.get(next);

                next += 1;
                this.runner.run(entry.spec(), entry.payload());
            }
        }
        finally
        {
            while (next < entries.size())
            {
                entries.get(next).payload().release();
                next += 1;
            }

            this.queue.endFlush();
            this.releaseLightmap();
            /* A soft flush must not leave depth writes or colour masks dirty for later world draws. */
            RenderSystem.depthMask(true);
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.setShaderColor(1F, 1F, 1F, 1F);
        }
    }
}

package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.fog.FogRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

import com.mojang.blaze3d.textures.GpuTextureView;

import java.util.List;
import java.util.function.Consumer;

/** An isolated GUI state keeps HUD clips out of the game's pending screen draw list. */
public final class HudGuiRenderer implements AutoCloseable
{
    public interface Target
    {
        void bbs$setHudTarget(GpuTextureView color, float width, float height);
    }

    private final GuiRenderState state = new GuiRenderState();
    private final GuiRenderer renderer;
    private GuiGraphicsExtractor context;
    private Batcher2D batcher;

    public HudGuiRenderer()
    {
        Minecraft client = Minecraft.getInstance();
        this.renderer = new GuiRenderer(this.state, client.renderBuffers().bufferSource(),
            client.gameRenderer.getSubmitNodeStorage(), client.gameRenderer.getFeatureRenderDispatcher(), List.of());
    }

    public void render(Framebuffer framebuffer, float width, float height, Consumer<Batcher2D> painter)
    {
        this.render(AdoptedTexture.view(framebuffer.getMainTexture()), width, height, painter);
    }

    public void render(GpuTextureView target, float width, float height, Consumer<Batcher2D> painter)
    {
        Minecraft client = Minecraft.getInstance();
        this.context = new GuiGraphicsExtractor(client, this.state, (int) Math.ceil(width), (int) Math.ceil(height));
        this.batcher = new Batcher2D(this.context);
        this.batcher.setFlushAction(this::flush);
        ((Target) this.renderer).bbs$setHudTarget(target, width, height);
        try
        {
            this.renderer.incrementFrameNumber();
            painter.accept(this.batcher);
            this.flush();
        }
        finally
        {
            this.state.reset();
            ((Target) this.renderer).bbs$setHudTarget(null, 0F, 0F);
        }
    }

    private void flush()
    {
        this.context.renderDeferredElements();
        try (RenderPassState scope = new RenderPassState())
        {
            GameRendererAccessor renderer = (GameRendererAccessor) Minecraft.getInstance().gameRenderer;
            this.renderer.render(renderer.bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
        }
    }

    @Override
    public void close()
    {
        this.renderer.close();
    }
}

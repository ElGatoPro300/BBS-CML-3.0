package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.texture.AdoptedTexture;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.render.fog.FogRenderer;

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
    private DrawContext context;
    private Batcher2D batcher;

    public HudGuiRenderer()
    {
        MinecraftClient client = MinecraftClient.getInstance();
        this.renderer = new GuiRenderer(this.state, client.getBufferBuilders().getEntityVertexConsumers(),
            client.gameRenderer.getEntityRenderCommandQueue(), client.gameRenderer.getEntityRenderDispatcher(), List.of());
    }

    public void render(Framebuffer framebuffer, float width, float height, Consumer<Batcher2D> painter)
    {
        this.render(AdoptedTexture.view(framebuffer.getMainTexture()), width, height, painter);
    }

    public void render(GpuTextureView target, float width, float height, Consumer<Batcher2D> painter)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        this.context = new DrawContext(client, this.state, (int) Math.ceil(width), (int) Math.ceil(height));
        this.batcher = new Batcher2D(this.context);
        this.batcher.setFlushAction(this::flush);
        ((Target) this.renderer).bbs$setHudTarget(target, width, height);
        try
        {
            this.renderer.incrementFrame();
            painter.accept(this.batcher);
            this.flush();
        }
        finally
        {
            this.state.clear();
            ((Target) this.renderer).bbs$setHudTarget(null, 0F, 0F);
        }
    }

    private void flush()
    {
        this.context.drawDeferredElements();
        try (RenderPassState scope = new RenderPassState())
        {
            GameRendererAccessor renderer = (GameRendererAccessor) MinecraftClient.getInstance().gameRenderer;
            this.renderer.render(renderer.bbs$getFogRenderer().getFogBuffer(FogRenderer.FogType.NONE));
        }
    }

    @Override
    public void close()
    {
        this.renderer.close();
    }
}

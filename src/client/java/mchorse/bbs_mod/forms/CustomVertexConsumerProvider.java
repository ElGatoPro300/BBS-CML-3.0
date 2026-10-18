package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobPickingDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.SequencedMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Immediate vertex consumer with optional per-draw layer hijack and color substitute.
 *
 * <p>Layer hijack callbacks are thread-local so an aborted form draw cannot leave a
 * stale {@link RenderType} hook for later draws (Phase D4).</p>
 */
public class CustomVertexConsumerProvider extends MultiBufferSource.BufferSource
{
    private static final ThreadLocal<Consumer<RenderType>> RUNNABLES = new ThreadLocal<>();

    private Function<VertexConsumer, VertexConsumer> substitute;
    private boolean ui;
    private boolean doubleSided;
    private RenderPassState drawState;

    public void restoreDrawTarget()
    {
        if (this.drawState != null && (!BBSRendering.isIrisWorldShadersEnabled() || BBSRendering.isRenderingOffscreen()))
        {
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, this.drawState.draw);
            this.drawState.restoreViewport();
        }
    }

    public static void drawLayer(RenderType layer)
    {
        StencilFormFramebuffer.rebindActive();

        Consumer<RenderType> runnable = RUNNABLES.get();

        if (runnable != null)
        {
            runnable.accept(layer);
        }

        StencilFormFramebuffer.rebindActive();
    }

    public static void hijackVertexFormat(Consumer<RenderType> runnable)
    {
        RUNNABLES.set(runnable);
    }

    public static void clearRunnables()
    {
        RUNNABLES.remove();
    }

    public CustomVertexConsumerProvider(ByteBufferBuilder allocator, SequencedMap<RenderType, ByteBufferBuilder> layers)
    {
        super(allocator, layers);
    }

    public void setSubstitute(Function<VertexConsumer, VertexConsumer> substitute)
    {
        this.substitute = substitute;

        if (this.substitute == null)
        {
            RecolorVertexConsumer.clearActiveColor();
        }
    }

    public void setUI(boolean ui)
    {
        this.ui = ui;
    }

    public boolean isUI()
    {
        return this.ui;
    }

    public boolean isDrawingDoubleSided()
    {
        return this.drawState != null && this.doubleSided;
    }

    public void drawDoubleSided(Runnable render)
    {
        boolean previous = this.doubleSided;
        this.doubleSided = true;

        try
        {
            render.run();
        }
        finally
        {
            this.doubleSided = previous;
        }
    }

    @Override
    public VertexConsumer getBuffer(RenderType renderLayer)
    {
        if (MobPoseRenderContext.isCollecting())
        {
            return DiscardingVertexConsumer.INSTANCE;
        }

        VertexConsumer buffer = super.getBuffer(renderLayer);

        if (this.substitute != null)
        {
            VertexConsumer apply = this.substitute.apply(buffer);

            if (apply != null)
            {
                return apply;
            }
        }

        return buffer;
    }

    @Override
    public void drawBuffer(RenderType layer, MeshData buffer)
    {
        RenderPassState previous = this.drawState;
        try (RenderPassState state = new RenderPassState())
        {
            this.drawState = state;
            if (MobPoseRenderContext.isPicking())
            {
                MobPickingDraw.draw(layer, buffer);
            }
            else
            {
                /* 26.2 removed RenderType.draw, so per-layer hooks run here instead of a mixin. */
                drawLayer(layer);
                ModelOutlineRenderer.get().captureLayer(buffer);
                this.restoreDrawTarget();
                ImmediateDraw.draw(buffer, layer, this.isDrawingDoubleSided());
            }
        }
        finally
        {
            this.drawState = previous;
        }
    }

    @Override
    public void endBatch()
    {
        super.endBatch();

        if (this.ui)
        {
            /* Force back the depth func because it seems like stuff rendered by a vertex
             * consumer is resetting the depth func to GL_LESS, and since this vertex consumer
             * is designed  */
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
        }
    }
}

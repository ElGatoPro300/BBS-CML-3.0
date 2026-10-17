package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobPickingDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

import java.util.SequencedMap;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Immediate vertex consumer with optional per-draw layer hijack and color substitute.
 *
 * <p>Layer hijack callbacks are thread-local so an aborted form draw cannot leave a
 * stale {@link RenderLayer} hook for later draws (Phase D4).</p>
 */
public class CustomVertexConsumerProvider extends VertexConsumerProvider.Immediate
{
    private static final ThreadLocal<Consumer<RenderLayer>> RUNNABLES = new ThreadLocal<>();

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

    public static void drawLayer(RenderLayer layer)
    {
        StencilFormFramebuffer.rebindActive();

        Consumer<RenderLayer> runnable = RUNNABLES.get();

        if (runnable != null)
        {
            runnable.accept(layer);
        }

        StencilFormFramebuffer.rebindActive();
    }

    public static void hijackVertexFormat(Consumer<RenderLayer> runnable)
    {
        RUNNABLES.set(runnable);
    }

    public static void clearRunnables()
    {
        RUNNABLES.remove();
    }

    public CustomVertexConsumerProvider(BufferAllocator allocator, SequencedMap<RenderLayer, BufferAllocator> layers)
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
    public VertexConsumer getBuffer(RenderLayer renderLayer)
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

    public void drawBuffer(RenderLayer layer, BuiltBuffer buffer)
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
                layer.draw(buffer);
            }
        }
        finally
        {
            this.drawState = previous;
        }
    }

    public void draw()
    {
        super.draw();

        if (this.ui)
        {
            /* Force back the depth func because it seems like stuff rendered by a vertex
             * consumer is resetting the depth func to GL_LESS, and since this vertex consumer
             * is designed  */
            GlStateManager._depthFunc(GL11.GL_ALWAYS);
        }
    }
}

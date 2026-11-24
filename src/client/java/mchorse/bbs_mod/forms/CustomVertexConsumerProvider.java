package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;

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
    private static RenderLayer lastLayer;

    private Function<VertexConsumer, VertexConsumer> substitute;
    private Function<RenderLayer, RenderLayer> layerSubstitute;
    private boolean ui;

    public static void drawLayer(RenderLayer layer)
    {
        StencilFormFramebuffer.rebindActive();

        Consumer<RenderLayer> runnable = RUNNABLES.get();

        if (runnable != null)
        {
            runnable.accept(layer);
        }

        StencilFormFramebuffer.rebindActive();
        /* The texture the layer draws with now (the hook may have bound the one of the form): the outline of a mob reads it for the cuboids put in this layer */
        OutlineMobShells.noteTexture(layer, RenderSystem.getShaderTexture(0));
    }

    /** @return the layer the last buffer was asked for, which the cuboid that is about to be drawn goes into */
    public static RenderLayer lastLayer()
    {
        return lastLayer;
    }

    public static void hijackVertexFormat(Consumer<RenderLayer> runnable)
    {
        RUNNABLES.set(runnable);
    }

    /** @return the hook that is set for the draw in progress, or {@code null} (to compose another one with it) */
    public static Consumer<RenderLayer> getHijack()
    {
        return RUNNABLES.get();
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

    /**
     * Draws every layer that is asked for as another one: the function returns the layer to use, or {@code null} to leave
     * that layer's vertices out (a glint-only redraw of an item drops the vanilla glint it already drew).
     */
    public void setLayerSubstitute(Function<RenderLayer, RenderLayer> layerSubstitute)
    {
        this.layerSubstitute = layerSubstitute;
    }

    public void setUI(boolean ui)
    {
        this.ui = ui;
    }

    public boolean isUI()
    {
        return this.ui;
    }

    @Override
    public VertexConsumer getBuffer(RenderLayer renderLayer)
    {
        /* Asking for another layer closes (draws) the buffer of the previous one: what a translucent mob has recorded for it must be written first. */
        MobQuadSorter.flushActive();

        if (this.layerSubstitute != null)
        {
            RenderLayer mapped = this.layerSubstitute.apply(renderLayer);

            if (mapped == null)
            {
                return DiscardingVertexConsumer.INSTANCE;
            }

            renderLayer = mapped;
        }

        lastLayer = renderLayer;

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

    public void draw()
    {
        super.draw();

        if (this.ui)
        {
            /* Force back the depth func because it seems like stuff rendered by a vertex
             * consumer is resetting the depth func to GL_LESS, and since this vertex consumer
             * is designed  */
            RenderSystem.depthFunc(GL11.GL_ALWAYS);
        }
    }
}

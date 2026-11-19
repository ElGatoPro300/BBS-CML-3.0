package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.render.FormColorBufferPass;
import mchorse.bbs_mod.effects.color.render.FormColorShaders;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;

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

    private Function<VertexConsumer, VertexConsumer> substitute;
    private boolean ui;
    private ColorScope colorScope;
    private final FormColorShaders colorShaders = new FormColorShaders();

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

    public FormColorShaders getColorShaders()
    {
        return this.colorShaders;
    }

    public ColorScope colorEffects(ColorEffects effects, MatrixStack root, boolean picking)
    {
        this.draw();

        return new ColorScope(effects, root, picking);
    }

    public boolean drawColorLayer(RenderLayer layer, BuiltBuffer buffer)
    {
        ColorScope scope = this.colorScope;

        if (scope == null || scope.picking || scope.effects.isNeutral())
        {
            return false;
        }

        layer.startDrawing();

        try
        {
            drawLayer(layer);
            ModelOutlineRenderer.get().captureLayer(buffer);
            FormColorBufferPass.render(buffer, scope.effects, scope.root, scope.picking);
        }
        finally
        {
            layer.endDrawing();
        }

        return true;
    }

    public final class ColorScope implements AutoCloseable
    {
        private final ColorEffects effects;
        private final MatrixStack root = new MatrixStack();
        private final boolean picking;
        private final ColorScope previous;

        private ColorScope(ColorEffects effects, MatrixStack root, boolean picking)
        {
            this.effects = effects;
            this.root.peek().getPositionMatrix().set(root.peek().getPositionMatrix());
            this.root.peek().getNormalMatrix().set(root.peek().getNormalMatrix());
            this.picking = picking;
            this.previous = CustomVertexConsumerProvider.this.colorScope;
            CustomVertexConsumerProvider.this.colorScope = this;
        }

        @Override
        public void close()
        {
            try
            {
                CustomVertexConsumerProvider.this.draw();
            }
            finally
            {
                CustomVertexConsumerProvider.this.colorScope = this.previous;
            }
        }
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

    @Override
    public VertexConsumer getBuffer(RenderLayer renderLayer)
    {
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

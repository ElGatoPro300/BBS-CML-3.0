package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.effects.color.ColorEffects;
import mchorse.bbs_mod.effects.color.render.FormColorBufferPass;
import mchorse.bbs_mod.effects.color.render.FormColorShaders;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobPickingDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormatElement;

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
    private RenderPipeline pipelineOverride;
    private Boolean depthWriteOverride;
    private Boolean depthTestOverride;
    private Boolean colorWriteOverride;
    private boolean blendOverride;
    private ColorScope colorScope;
    private final FormColorShaders colorShaders = new FormColorShaders();

    public final class LayerScope implements AutoCloseable
    {
        private final RenderPipeline pipeline = CustomVertexConsumerProvider.this.pipelineOverride;
        private final Boolean depthTest = CustomVertexConsumerProvider.this.depthTestOverride;
        private final Boolean depth = CustomVertexConsumerProvider.this.depthWriteOverride;
        private final Boolean color = CustomVertexConsumerProvider.this.colorWriteOverride;
        private final boolean blend = CustomVertexConsumerProvider.this.blendOverride;

        private LayerScope(RenderPipeline pipeline, Boolean depth, Boolean color, boolean blend, Boolean depthTest)
        {
            if (pipeline != null)
            {
                CustomVertexConsumerProvider.this.pipelineOverride = pipeline;
            }
            if (depth != null)
            {
                CustomVertexConsumerProvider.this.depthWriteOverride = depth;
            }
            if (color != null)
            {
                CustomVertexConsumerProvider.this.colorWriteOverride = color;
            }
            if (depthTest != null)
            {
                CustomVertexConsumerProvider.this.depthTestOverride = depthTest;
            }
            CustomVertexConsumerProvider.this.blendOverride |= blend;
        }

        @Override
        public void close()
        {
            CustomVertexConsumerProvider.this.pipelineOverride = this.pipeline;
            CustomVertexConsumerProvider.this.depthWriteOverride = this.depth;
            CustomVertexConsumerProvider.this.depthTestOverride = this.depthTest;
            CustomVertexConsumerProvider.this.colorWriteOverride = this.color;
            CustomVertexConsumerProvider.this.blendOverride = this.blend;
        }
    }

    public LayerScope withLayerState(RenderPipeline pipeline, Boolean depthWrite, Boolean colorWrite, boolean blend)
    {
        return this.withLayerState(pipeline, depthWrite, colorWrite, blend, null);
    }

    public LayerScope withLayerState(RenderPipeline pipeline, Boolean depthWrite, Boolean colorWrite, boolean blend, Boolean depthTest)
    {
        return new LayerScope(pipeline, depthWrite, colorWrite, blend, depthTest);
    }

    public RenderPipeline resolvePipeline(RenderPipeline source)
    {
        if (this.drawState == null)
        {
            return source;
        }

        RenderPipeline program = source.getVertexFormat().getElements().contains(VertexFormatElement.COLOR) ? this.pipelineOverride : null;

        if (program == null && this.depthWriteOverride == null && this.colorWriteOverride == null && this.depthTestOverride == null && !this.blendOverride)
        {
            return source;
        }

        return PipelineVariants.get(source, program,
            this.depthWriteOverride == null ? source.isWriteDepth() : this.depthWriteOverride,
            this.colorWriteOverride == null ? source.isWriteColor() : this.colorWriteOverride,
            this.blendOverride, this.depthTestOverride);
    }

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

        drawLayer(layer);
        ModelOutlineRenderer.get().captureLayer(buffer);
        FormColorBufferPass.render(buffer, scope.effects, scope.root, scope.picking);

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

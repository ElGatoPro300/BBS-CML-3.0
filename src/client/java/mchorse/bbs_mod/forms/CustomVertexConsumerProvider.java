package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.MultiBufferSource;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobPickingDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.CompareOp;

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
    private static RenderType lastLayer;

    private Function<VertexConsumer, VertexConsumer> substitute;
    private Function<RenderType, RenderType> layerSubstitute;
    private boolean ui;
    private boolean doubleSided;
    private RenderPassState drawState;
    private RenderPipeline pipelineOverride;
    private Boolean depthWriteOverride;
    private Boolean depthTestOverride;
    private Boolean colorWriteOverride;
    private boolean blendOverride;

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

        RenderPipeline program = source.getVertexFormatBinding(0).contains("Color") ? this.pipelineOverride : null;

        if (program == null && this.depthWriteOverride == null && this.colorWriteOverride == null && this.depthTestOverride == null && !this.blendOverride)
        {
            return source;
        }

        return PipelineVariants.get(source, program,
            this.depthWriteOverride == null ? (source.getDepthStencilState() != null && source.getDepthStencilState().writeDepth()) : this.depthWriteOverride,
            this.colorWriteOverride == null ? (source.getColorTargetStates().get(0).writeMask() != 0) : this.colorWriteOverride,
            this.blendOverride, this.depthTestOverride);
    }

    public void restoreDrawTarget()
    {
        if (this.drawState != null && (!BBSRendering.isIrisWorldShadersEnabled() || BBSRendering.isRenderingIsolatedContent()))
        {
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
        /* The texture the layer draws with now (the hook may have bound the one of the form): the outline of a mob reads it for the cuboids put in this layer */
        OutlineMobShells.noteTexture(layer, ModelVAORenderer.getTexture());
    }

    /** @return the layer the last buffer was asked for, which the cuboid that is about to be drawn goes into */
    public static RenderType lastLayer()
    {
        return lastLayer;
    }

    public static void hijackVertexFormat(Consumer<RenderType> runnable)
    {
        RUNNABLES.set(runnable);
    }

    /** @return the hook that is set for the draw in progress, or {@code null} (to compose another one with it) */
    public static Consumer<RenderType> getHijack()
    {
        return RUNNABLES.get();
    }

    public static void clearRunnables()
    {
        RUNNABLES.remove();
    }

    public CustomVertexConsumerProvider(ByteBufferBuilder allocator, SequencedMap<RenderType, ByteBufferBuilder> layers)
    {
        super(allocator, layers);
    }

    public boolean drawColorLayer(RenderType layer, MeshData buffer)
    {
        return false;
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
    public void setLayerSubstitute(Function<RenderType, RenderType> layerSubstitute)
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

        /* Asking for another layer closes (draws) the buffer of the previous one: what a translucent mob has recorded for it must be written first. */
        MobQuadSorter.flushActive();

        if (this.layerSubstitute != null)
        {
            RenderType mapped = this.layerSubstitute.apply(renderLayer);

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

    @Override
    public void drawBuffer(RenderType layer, MeshData buffer)
    {
        RenderPassState previous = this.drawState;
        try (RenderPassState state = new RenderPassState())
        {
            this.drawState = state;
            /* Use the exact picker program whose Target was set by the form's layer hook.
             * A native layer variant may compile a different program with an unset Target. */
            if (MobPoseRenderContext.isPicking() || this.pipelineOverride != null && this.pipelineOverride == BBSShaders.pickerModelsPipeline)
            {
                MobPickingDraw.draw(layer, buffer);
            }
            else
            {
                /* 26.2 removed RenderType.draw, so per-layer hooks run here instead of a mixin. */
                GlintLayers.beginDraw(layer);

                boolean pbr = FramebufferEmission.filling() && this.pipelineOverride == null
                    && FramebufferEmission.claimTexture(ShaderDrawScope.getLayerTextureId(layer));
                try (LayerScope material = pbr ? this.withLayerState(BBSShaders.modelPipeline, null, null, true) : null)
                {
                    if (pbr)
                    {
                        FramebufferEmission.prepareMeshProgram(BBSShaders.getModel());
                    }
                    drawLayer(layer);

                    /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
                    if (!GlintContext.isActive())
                    {
                        ModelOutlineRenderer.get().captureLayer(buffer, RenderPipelineUtils.pipeline(layer).getVertexFormatBinding(0));
                    }

                    this.restoreDrawTarget();
                    RenderPipeline pipeline = this.resolvePipeline(RenderPipelineUtils.pipeline(layer));

                    /* The depth a layer scope asks for wins over the one of the pass around it; color stays closed when either closes it */
                    try (GlState.WriteScope writes = this.depthWriteOverride == null ? null : GlState.overrideWrites(this.depthWriteOverride, GlState.getColorWriteOverride()))
                    {
                        ImmediateDraw.draw(buffer, layer, this.isDrawingDoubleSided(), pipeline);
                    }
                }
                finally
                {
                    GlintLayers.endDraw(layer);
                }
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
            GlState._depthFunc(CompareOp.ALWAYS_PASS);
        }
    }
}

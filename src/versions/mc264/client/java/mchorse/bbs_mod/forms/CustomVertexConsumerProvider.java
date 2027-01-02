package mchorse.bbs_mod.forms;

import mchorse.bbs_mod.client.BBSPrograms;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.HoleBatch;
import mchorse.bbs_mod.client.rendering.holes.HoleTarget;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.client.rendering.soft.FadedPrograms;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.effects.color.render.SurfaceBlend;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.effects.glint.render.GlintContext;
import mchorse.bbs_mod.effects.glint.render.GlintLayers;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.forms.renderers.mob.DiscardingVertexConsumer;
import mchorse.bbs_mod.forms.renderers.mob.MobPackColorPass;
import mchorse.bbs_mod.forms.renderers.mob.MobPickingDraw;
import mchorse.bbs_mod.forms.renderers.mob.MobPoseRenderContext;
import mchorse.bbs_mod.forms.renderers.mob.MobQuadSorter;
import mchorse.bbs_mod.forms.renderers.outline.ModelOutlineRenderer;
import mchorse.bbs_mod.forms.renderers.outline.geometry.OutlineMobShells;
import mchorse.bbs_mod.forms.renderers.utils.RecolorVertexConsumer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.modifiers.bevel.EdgeAmount;
import mchorse.bbs_mod.modifiers.bevel.RoundingVertexConsumer;
import mchorse.bbs_mod.modifiers.geometry.CutQuads;
import mchorse.bbs_mod.modifiers.geometry.GeometryStream;
import mchorse.bbs_mod.platform.BuiltMesh;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.ThrownTridentRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.resources.model.ModelBakery;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.ArrayList;
import java.util.List;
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
    private GeometryStream stream;
    /** How much the edges of what is drawn now are rounded, or {@code null}. */
    private EdgeAmount rounding;
    /** The ones that wait for the boxes to be whole. */
    private List<RoundingVertexConsumer> boxes = new ArrayList<>();
    /** The holes of what is drawn now, when it has a picture of its own for them, or {@code null}. */
    private Holes holes;
    private boolean ui;
    private boolean doubleSided;
    private RenderPassState drawState;
    private RenderPipeline pipelineOverride;
    private Boolean depthWriteOverride;
    private Boolean depthTestOverride;
    private Boolean colorWriteOverride;
    private boolean blendOverride;
    /** What draws every layer in place of its own program, or {@code null}. */
    private GpuProgram ownProgram;
    /** Whether the draw in progress only says where its points go ({@link #foresee}). */
    private boolean tracing;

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

    /**
     * Draws once with a program, and with the textures, the blend and the depth that the hook sets on each layer, in place of
     * the ones of the layer.
     */
    public void withProgram(GpuProgram program, Consumer<RenderType> hook, Runnable draw)
    {
        Consumer<RenderType> previousHook = RUNNABLES.get();
        GpuProgram previous = this.ownProgram;

        this.ownProgram = program;
        RUNNABLES.set(hook);

        try
        {
            draw.run();
            this.endBatch();
        }
        finally
        {
            this.ownProgram = previous;
            RUNNABLES.set(previousHook);
        }
    }

    public RenderPipeline resolvePipeline(RenderPipeline original)
    {
        RenderPipeline source = FadedPrograms.of(original);

        if (this.drawState == null)
        {
            return source;
        }

        boolean colored = source.getVertexFormat().contains("Color");
        RenderPipeline program = colored ? this.pipelineOverride : null;
        /* With a shader pack the redraws keep the program of the layer, which the pack draws with its own */
        SurfaceBlend surface = program != null || colored && VanillaFormColorPass.usesPack() ? MobPackColorPass.redrawingBlend() : null;

        if (program == null && surface == null && this.depthWriteOverride == null && this.colorWriteOverride == null && this.depthTestOverride == null && !this.blendOverride)
        {
            return source;
        }

        boolean halo = surface == SurfaceBlend.HALO;
        boolean haloDepth = surface == SurfaceBlend.HALO_DEPTH;

        return PipelineVariants.get(source, program,
            this.depthWriteOverride == null ? haloDepth || surface == null && (source.getDepthStencilState() != null && source.getDepthStencilState().writeDepth()) : this.depthWriteOverride,
            this.colorWriteOverride == null ? !haloDepth && (source.getColorTargetStates().get(0).writeMask() != 0) : this.colorWriteOverride,
            this.blendOverride || surface != null, halo ? Boolean.FALSE : haloDepth ? Boolean.TRUE : this.depthTestOverride, surface);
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

        /* The game binds it later, and the hook and the outlines read the one that is bound now */
        int texture = ShaderDrawScope.getLayerTextureId(layer);

        if (texture > 0)
        {
            ShaderDrawScope.setShaderTexture(0, texture);
        }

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

    /** The layers with a buffer of their own, so drawing with one of them does not end the one before. */
    private static SequencedMap<RenderType, ByteBufferBuilder> ownLayers()
    {
        SequencedMap<RenderType, ByteBufferBuilder> layers = new Object2ObjectLinkedOpenHashMap<>();
        List<RenderType> own = new ArrayList<>(List.of(
            Sheets.cutoutBlockItemSheet(), Sheets.cutoutItemSheet(), Sheets.translucentBlockItemSheet(),
            Sheets.translucentItemSheet(), RenderTypes.solidMovingBlock(), RenderTypes.cutoutMovingBlock(),
            RenderTypes.translucentMovingBlock(), RenderTypes.armorEntityGlint(),
            RenderTypes.waterMask(), RenderTypes.entitySolid(ThrownTridentRenderer.TRIDENT_LOCATION)
        ));

        own.addAll(ModelBakery.DESTROY_TYPES);

        for (RenderType layer : own)
        {
            layers.put(layer, new ByteBufferBuilder(layer.canConsolidateConsecutiveGeometry() ? RenderType.BIG_BUFFER_SIZE : RenderType.SMALL_BUFFER_SIZE));
        }

        return layers;
    }

    public CustomVertexConsumerProvider()
    {
        this(new ByteBufferBuilder(512 * 1024), ownLayers());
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

    /**
     * Runs a draw whose points the geometry modifiers move. It has a place of its own and not the one of the tint, which many draws set and take away.
     *
     * @param stream what is done to them, or {@code null} for nothing
     */
    public void deforming(GeometryStream stream, Runnable draw)
    {
        GeometryStream previous = this.stream;

        if (previous != null)
        {
            previous.flush();
        }

        this.stream = stream;

        try
        {
            draw.run();

            if (stream != null)
            {
                stream.close();
            }
        }
        finally
        {
            this.stream = previous;
        }
    }

    /**
     * Runs a draw whose points are where they have to be already, and that has a picture of its own for what it loses. It gives an overlay to all its vertices.
     *
     * @param holes {@code null} for nothing
     */
    public void holed(Holes holes, Runnable draw)
    {
        Holes previous = this.holes;

        this.holes = holes;

        try
        {
            this.deforming(null, draw);
        }
        finally
        {
            this.holes = previous;
        }
    }

    /**
     * For a draw that went to a queue: what is stuck to it is drawn before, and has to know where its points are going to be. The draw is made with nothing written, and only when something asks;
     * what is worked out serves for the one that waits too.
     *
     * @param draw writes the same points to this provider, with no state of its own
     */
    public void foresee(Runnable draw)
    {
        GeometryStream stream = this.stream;

        if (stream != null)
        {
            stream.foresee(() -> this.trace(stream, draw));
        }
    }

    private void trace(GeometryStream stream, Runnable draw)
    {
        boolean previous = this.tracing;

        this.tracing = true;

        try
        {
            OutlineMobShells.without(() -> this.deforming(stream, draw));
        }
        finally
        {
            this.tracing = previous;
        }
    }

    /**
     * Runs a draw whose boxes have their edges rounded, before anything else is done to their points. A draw that waits in a queue has to do it inside.
     *
     * @param amount {@code null} for sharp ones
     */
    public void rounding(EdgeAmount amount, Runnable draw)
    {
        EdgeAmount previous = this.rounding;
        List<RoundingVertexConsumer> waiting = this.boxes;

        this.flushBoxes();
        this.boxes = new ArrayList<>();
        this.rounding = amount;

        try
        {
            draw.run();
            this.flushBoxes();
        }
        finally
        {
            this.boxes = waiting;
            this.rounding = previous;
        }
    }

    /** @return how much the edges of what is drawn now are rounded, or {@code null} for nothing */
    public EdgeAmount getRounding()
    {
        return this.rounding;
    }

    private void flushBoxes()
    {
        this.boxes.forEach(RoundingVertexConsumer::flush);
    }

    /** Whether nothing of what is written now is drawn: it only says where its points go. */
    public boolean isTracing()
    {
        return this.tracing;
    }

    /** @return what is done to the points of the draw in progress, for one that is going to wait in a queue, or {@code null} */
    public GeometryStream getStream()
    {
        return this.stream;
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
        VertexConsumer buffer = this.getBuffer(renderLayer, this.stream == null ? this.holes != null : this.stream.isHoled());

        if (this.rounding == null || renderLayer.primitiveTopology() != VertexFormat.Mode.QUADS)
        {
            return buffer;
        }

        RoundingVertexConsumer rounded = new RoundingVertexConsumer(buffer, this.rounding);

        this.boxes.add(rounded);

        return rounded;
    }

    /** @param holed whether what is going to be written can lose something, and gives all its vertices an overlay to say where if the layer it goes to asks for it ({@link HoleTarget#needsPlace}) */
    public VertexConsumer getBuffer(RenderType renderLayer, boolean holed)
    {
        if (MobPoseRenderContext.isCollecting())
        {
            return DiscardingVertexConsumer.create();
        }

        this.flushBoxes();

        if (this.tracing)
        {
            return this.stream == null || renderLayer.primitiveTopology() != VertexFormat.Mode.QUADS ? DiscardingVertexConsumer.create() : this.stream.wrap(DiscardingVertexConsumer.create());
        }

        /* Asking for another layer closes (draws) the buffer of the previous one: what a translucent mob has recorded for it must be written first. */
        MobQuadSorter.flushActive();

        if (this.stream != null)
        {
            this.stream.flush();
        }

        if (this.layerSubstitute != null)
        {
            RenderType mapped = this.layerSubstitute.apply(renderLayer);

            if (mapped == null)
            {
                return DiscardingVertexConsumer.create();
            }

            renderLayer = mapped;
        }

        if (holed && renderLayer.primitiveTopology() == VertexFormat.Mode.QUADS)
        {
            renderLayer = PlacedLayer.of(renderLayer);
        }

        lastLayer = renderLayer;

        if (HoleBatch.ownOf(renderLayer) != (this.stream == null ? this.holes : null))
        {
            /* What has a picture of its own shares its draw with nothing */
            this.endBatch(renderLayer);
            HoleBatch.forget(renderLayer);
        }

        VertexConsumer buffer = super.getBuffer(renderLayer);

        HoleTarget.note(renderLayer, null);

        if (this.substitute != null)
        {
            VertexConsumer apply = this.substitute.apply(buffer);

            if (apply != null)
            {
                buffer = apply;
            }
        }

        /* Only faces can be cut: a layer of lines goes as it is */
        return this.stream == null || renderLayer.primitiveTopology() != VertexFormat.Mode.QUADS ? buffer : this.stream.wrap(buffer, CutQuads.of(renderLayer), HoleTarget.take());
    }

    private void drawOwn(RenderType layer, MeshData buffer)
    {
        RenderPipeline pipeline = Programs.pipeline(this.ownProgram);
        Consumer<Matrix4f> layering = ((RenderSetupAccessor) (Object) ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup()).bbs$getLayeringTransform().getModifier();
        Matrix4fStack modelView = RenderSystem.getModelViewStack();

        drawLayer(layer);
        CutQuads.take(layer);
        this.restoreDrawTarget();
        modelView.pushMatrix();

        if (layering != null)
        {
            layering.accept(modelView);
        }

        if (HoleBatch.isWaiting(layer))
        {
            HoleBatch.begin(layer, pipeline, true);
        }

        try
        {
            ImmediateDraw.draw(buffer, pipeline, this.ownProgram, true);
        }
        finally
        {
            HoleBatch.end();
            modelView.popMatrix();
        }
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
            else if (this.ownProgram != null)
            {
                this.drawOwn(layer, buffer);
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
                        FramebufferEmission.prepareMeshProgram(BBSPrograms.getModel());
                    }
                    drawLayer(layer);

                    CutQuads cuts = CutQuads.take(layer);

                    /* The glint redraws are not part of the silhouette: their layers hold the glint of the form, not its geometry */
                    if (!GlintContext.isActive())
                    {
                        ModelOutlineRenderer.get().captureLayer(new BuiltMesh(buffer, RenderPipelineUtils.pipeline(layer).getVertexFormat()), cuts, HoleBatch.holesOf(layer));
                    }

                    this.restoreDrawTarget();
                    RenderPipeline source = RenderPipelineUtils.pipeline(layer);
                    RenderPipeline resolved = this.resolvePipeline(source);
                    RenderPipeline pipeline = PlacedFormats.isPlaced(source.getVertexFormat()) ? PlacedLayer.withRoom(resolved) : resolved;

                    if (HoleBatch.isWaiting(layer))
                    {
                        HoleBatch.begin(layer, pipeline, pipeline != source);
                    }

                    /* The depth a layer scope asks for wins over the one of the pass around it; color stays closed when either closes it */
                    try (GlState.WriteScope writes = this.depthWriteOverride == null ? null : GlState.overrideWrites(this.depthWriteOverride, GlState.getColorWriteOverride()))
                    {
                        this.drawFaded(layer, buffer, pipeline);
                    }
                }
                finally
                {
                    HoleBatch.end();
                    GlintLayers.endDraw(layer);
                }
            }
        }
        finally
        {
            this.drawState = previous;
        }
    }

    /** The glint of the game is added light: what fades is its color, and not its alpha. Some layers have it along with what it covers, and {@link FadedPrograms} fades those. */
    private void drawFaded(RenderType layer, MeshData buffer, RenderPipeline pipeline)
    {
        float fade = FadedPrograms.hasGlint(RenderPipelineUtils.pipeline(layer)) ? 1F : GlintLayers.getFade(layer);
        float[] color = ShaderDrawScope.getColorArray();

        if (fade < 1F)
        {
            ShaderDrawScope.setColor(color[0] * fade, color[1] * fade, color[2] * fade, color[3]);
        }

        try
        {
            ImmediateDraw.draw(buffer, layer, this.isDrawingDoubleSided(), pipeline);
        }
        finally
        {
            if (fade < 1F)
            {
                ShaderDrawScope.setColor(color[0], color[1], color[2], color[3]);
            }
        }
    }

    @Override
    public void endBatch()
    {
        this.flushBoxes();
        this.boxes.clear();

        if (this.stream != null)
        {
            this.stream.close();
        }

        if (this.tracing)
        {
            return;
        }

        super.endBatch();

        if (this.ui)
        {
            /* Force back the depth func because it seems like stuff rendered by a vertex
             * consumer is resetting the depth func to GL_LESS, and since this vertex consumer
             * is designed  */
            GlState.depthFunc(GL11.GL_ALWAYS);
        }
    }
}

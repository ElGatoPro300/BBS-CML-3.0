package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;

import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;

import java.util.List;
import java.util.function.Consumer;

/** Immediate BBS geometry keeps the caller's framebuffer, viewport and texture bindings. */
public final class ImmediateDraw
{
    /** The corners of a quad in the order its two triangles are drawn. */
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};

    public static void draw(MeshData buffer, RenderPipeline pipeline)
    {
        draw(buffer, pipeline, false);
    }

    /** @param preserveBlend whether the blend the caller set replaces the one of the pipeline */
    public static void draw(MeshData buffer, RenderPipeline pipeline, boolean preserveBlend)
    {
        RenderPearlDraw.draw(buffer, BBSRendering.resolveImmediatePipeline(pipeline), List.of(), RenderSystem.getModelViewMatrix(), new Matrix4f(), preserveBlend);
    }

    /** The pipeline is its own program here. */
    public static void draw(MeshData buffer, RenderPipeline pipeline, RenderPipeline program)
    {
        draw(buffer, pipeline);
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, RenderPipeline program, boolean preserveBlend)
    {
        draw(buffer, pipeline, preserveBlend);
    }

    /**
     * Draws with the layer's pipeline, binding the textures its render setup declares and
     * applying its depth and cull state the way the layer's own render pass would.
     */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided)
    {
        draw(buffer, layer, doubleSided, RenderPipelineUtils.pipeline(layer));
    }

    /** Keeps the layer textures and transforms while applying scoped pipeline state. */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided, RenderPipeline pipeline)
    {
        RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup();
        Matrix4f modelView = RenderSystem.getModelViewMatrix();
        Consumer<Matrix4f> layering = setup.bbs$getLayeringTransform().getModifier();

        if (layering != null)
        {
            layering.accept(modelView);
        }

        RenderPipeline effective = doubleSided ? PipelineVariants.doubleSided(pipeline) : pipeline;
        Boolean depthTest = GlState.getDepthTestOverride();
        CompareOp depthFunc = GlState.getDepthFuncOverride();
        Boolean polygonOffset = GlState.getPolygonOffsetEnabled();
        boolean cull = GlState.isCullEnabled();

        /* How a layer is compared is its own, whatever is set around it: the glint of an item only goes where the depth is the one of the item */
        GlState.setDepthTestOverride(null);
        GlState.setDepthFuncOverride(null);
        GlState.setPolygonOffsetEnabled(null);
        GlState.enableCull();

        try
        {
            RenderPearlDraw.draw(buffer, effective, LayerTextures.of(layer), modelView, setup.bbs$getTextureTransform().createMatrix());
        }
        finally
        {
            GlState.setDepthTestOverride(depthTest);
            GlState.setDepthFuncOverride(depthFunc);
            GlState.setPolygonOffsetEnabled(polygonOffset);

            if (!cull)
            {
                GlState.disableCull();
            }
        }
    }

    /** Owns an uploaded vertex buffer; the source MeshData may be released immediately. */
    public static final class Mesh implements AutoCloseable
    {
        private final MeshData.DrawState parameters;
        private GpuBuffer buffer;

        private Mesh(MeshData built)
        {
            this.parameters = built.drawState();
            this.buffer = RenderSystem.getDevice().createBuffer(() -> "bbs:retained", GpuBuffer.USAGE_VERTEX, built.vertexBuffer());
        }

        @Override
        public void close()
        {
            if (this.buffer != null)
            {
                this.buffer.close();
            }
            this.buffer = null;
        }
    }

    public static Mesh upload(MeshData buffer)
    {
        try (buffer)
        {
            return new Mesh(buffer);
        }
    }

    /** Draws retained geometry without re-uploading vertices; it keeps the layer's atlas sampler as well as its texture. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, Matrix4f modelView, RenderType layer)
    {
        draw(mesh, pipeline, modelView, layer, null);
    }

    /**
     * @param runs for a mesh of quads, the order they are drawn in: the first vertex of each group and how many it has, one group after another. {@code null} leaves them in the one they have
     */
    public static void draw(Mesh mesh, RenderPipeline pipeline, Matrix4f modelView, RenderType layer, int[] runs)
    {
        if (mesh.buffer == null || pipeline == null)
        {
            return;
        }

        List<PreparedRenderType.Texture> layerTextures = layer != null ? LayerTextures.of(layer) : List.of();

        if (runs != null)
        {
            RenderPearlDraw.drawIndexed(mesh.buffer.slice(), indicesOf(runs), pipeline, layerTextures, modelView, null, false);

            return;
        }

        RenderPearlDraw.drawRetained(mesh.buffer.slice(), mesh.parameters, pipeline, layerTextures, modelView, null);
    }

    private static int[] indicesOf(int[] runs)
    {
        int vertices = 0;

        for (int run = 1; run < runs.length; run += 2)
        {
            vertices += runs[run];
        }

        int[] indices = new int[vertices / 4 * QUAD.length];
        int index = 0;

        for (int run = 0; run < runs.length; run += 2)
        {
            for (int quad = runs[run]; quad < runs[run] + runs[run + 1]; quad += 4)
            {
                for (int corner : QUAD)
                {
                    indices[index] = quad + corner;
                    index += 1;
                }
            }
        }

        return indices;
    }
}

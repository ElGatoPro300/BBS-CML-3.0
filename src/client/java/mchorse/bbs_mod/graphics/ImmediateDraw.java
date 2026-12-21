package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;

import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.buffers.GpuBuffer;

import java.util.List;
import java.util.function.Consumer;

/** Immediate BBS geometry keeps the caller's framebuffer, viewport and texture bindings. */
public final class ImmediateDraw
{
    public static void draw(MeshData buffer, RenderPipeline pipeline)
    {
        draw(buffer, pipeline, false);
    }

    /** @param preserveBlend whether the blend the caller set replaces the one of the pipeline */
    public static void draw(MeshData buffer, RenderPipeline pipeline, boolean preserveBlend)
    {
        RenderPearlDraw.draw(buffer, BBSRendering.resolveImmediatePipeline(pipeline), List.of(), RenderSystem.getModelViewMatrixCopy(), new Matrix4f(), preserveBlend);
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
        Matrix4f modelView = RenderSystem.getModelViewMatrixCopy();
        Consumer<Matrix4f> layering = setup.bbs$getLayeringTransform().getModifier();

        if (layering != null)
        {
            layering.accept(modelView);
        }

        RenderPipeline effective = doubleSided ? PipelineVariants.doubleSided(pipeline) : pipeline;

        RenderPearlDraw.draw(buffer, effective, LayerTextures.of(layer), modelView, setup.bbs$getTextureTransform().createMatrix());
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
        if (mesh.buffer == null || pipeline == null)
        {
            return;
        }

        List<PreparedRenderType.Texture> layerTextures = layer != null ? LayerTextures.of(layer) : List.of();

        RenderPearlDraw.drawRetained(mesh.buffer.slice(), mesh.parameters, pipeline, layerTextures, modelView, null);
    }

}

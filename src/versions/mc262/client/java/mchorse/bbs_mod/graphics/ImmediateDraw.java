package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.HoleSources;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;
import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupAccessor;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderType;

import org.joml.Matrix4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.IndexType;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;
import java.util.List;
import java.util.function.Consumer;

/** Immediate BBS geometry keeps the caller's framebuffer, viewport and texture bindings. */
public final class ImmediateDraw
{
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};

    public static void draw(MeshData buffer, RenderPipeline pipeline)
    {
        draw(buffer, pipeline, BBSRendering.getImmediateProgram(pipeline));
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader)
    {
        draw(buffer, pipeline, shader, false);
    }

    /**
     * Draws with the layer's pipeline, binding the textures its render setup declares and
     * applying its depth and cull state the way the layer's own render pass would.
     */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided)
    {
        draw(buffer, layer, doubleSided, layer.pipeline());
    }

    /** Keeps the layer textures and transforms while applying scoped pipeline state. */
    public static void draw(MeshData buffer, RenderType layer, boolean doubleSided, RenderPipeline pipeline)
    {
        boolean cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean polygonOffset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        float offsetFactor = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_FACTOR);
        float offsetUnits = GL11.glGetFloat(GL11.GL_POLYGON_OFFSET_UNITS);

        try (RenderPassState.Depth depth = new RenderPassState.Depth())
        {
            applyDepthStencil(pipeline.getDepthStencilState());

            if (pipeline.isCull() && !doubleSided)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }

            RenderSetupAccessor setup = (RenderSetupAccessor) (Object) ((RenderLayerAccessor) (Object) layer).bbs$getRenderSetup();
            Matrix4f modelView = RenderSystem.getModelViewMatrix();

            /* Decals such as shadows and glints are nudged toward the camera like vanilla layers. */
            Consumer<Matrix4f> layering = setup.bbs$getLayeringTransform().getModifier();

            if (layering != null)
            {
                layering.accept(modelView);
            }

            draw(buffer, pipeline, Programs.vanilla(BBSRendering.getImmediateProgram(pipeline)), false, LayerTextures.of(layer), modelView, setup.bbs$getTextureTransform().createMatrix());
        }
        finally
        {
            if (cull)
            {
                GlStateManager._enableCull();
            }
            else
            {
                GlStateManager._disableCull();
            }

            DepthConvention.polygonOffset(offsetFactor, offsetUnits);

            if (polygonOffset)
            {
                GlStateManager._enablePolygonOffset();
            }
            else
            {
                GlStateManager._disablePolygonOffset();
            }
        }
    }

    private static void applyDepthStencil(DepthStencilState state)
    {
        if (state == null)
        {
            GlStateManager._disableDepthTest();

            return;
        }

        GlStateManager._enableDepthTest();
        GlStateManager._depthFunc(GlConst.toGl(state.depthTest()));
        GlStateManager._depthMask(state.writeDepth());

        /* Decals such as shadows rely on the pipeline's depth bias to avoid z-fighting. */
        if (state.depthBiasScaleFactor() != 0F || state.depthBiasConstant() != 0F)
        {
            GlStateManager._enablePolygonOffset();
            DepthConvention.polygonOffset(state.depthBiasScaleFactor(), state.depthBiasConstant());
        }
        else
        {
            GlStateManager._disablePolygonOffset();
        }
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader, boolean preserveBlend)
    {
        draw(buffer, pipeline, shader, preserveBlend, List.of(), RenderSystem.getModelViewMatrix(), new Matrix4f());
    }

    private static void draw(MeshData buffer, RenderPipeline pipeline, GlProgram shader, boolean preserveBlend, List<PreparedRenderType.Texture> textures, Matrix4f modelView, Matrix4f textureMatrix)
    {
        try (buffer)
        {
            if (shader == null || shader.getProgramId() <= 0)
            {
                return;
            }
            boolean blendEnabled = !preserveBlend && GL11.glIsEnabled(GL11.GL_BLEND);
            int srcRgb = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
            int dstRgb = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
            int srcAlpha = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
            int dstAlpha = preserveBlend ? 0 : GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
            try
            {
                /* Apply pipeline blend and layer Sampler0 before ShaderDrawScope so Iris locks the
                 * pipeline's blend state and binds PBR companions for the layer's actual albedo. */
                if (!preserveBlend)
                {
                    applyBlend(pipeline);
                }
                if (!textures.isEmpty())
                {
                    LayerTextures.bind(textures);
                }
                try (ShaderDrawScope scope = new ShaderDrawScope(shader, modelView, buffer.drawState().format().contains("UV2"), textureMatrix))
                {
                    if (!textures.isEmpty())
                    {
                        LayerTextures.bind(textures);
                    }
                    int normal = GL20.glGetUniformLocation(shader.getProgramId(), "NormalMat");
                    if (normal >= 0)
                    {
                        GL20.glUniformMatrix3fv(normal, false, new float[] {1F, 0F, 0F, 0F, 1F, 0F, 0F, 0F, 1F});
                    }
                    MeshData.DrawState parameters = buffer.drawState();
                    VertexFormat format = parameters.format();
                    int vao = GL30.glGenVertexArrays();
                    try (GpuBuffer vbo = RenderSystem.getDevice().createBuffer(() -> "bbs:immediate", GpuBuffer.USAGE_VERTEX, buffer.vertexBuffer()))
                    {
                        GL30.glBindVertexArray(vao);
                        int vertexBuffer = ((GlGpuBufferAccessor) vbo).bbs$getId();
                        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vertexBuffer);
                        bindAttributes(shader, format);
                        drawElements(parameters);
                    }
                    finally
                    {
                        GL30.glDeleteVertexArrays(vao);
                    }
                }
            }
            finally
            {
                if (!preserveBlend)
                {
                    if (blendEnabled)
                    {
                        GlStateManager._enableBlend();
                    }
                    else
                    {
                        GlStateManager._disableBlend();
                    }
                    GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
                }
            }
        }
    }

    private static void applyBlend(RenderPipeline pipeline)
    {
        if (pipeline.getColorTargetState() != null && pipeline.getColorTargetState().blendFunction().isPresent() && !StencilFormFramebuffer.isPickPassActive())
        {
            BlendFunction blend = pipeline.getColorTargetState().blendFunction().get();
            GlStateManager._enableBlend();
            GlStateManager._blendFuncSeparate(
                GlConst.toGl(blend.color().sourceFactor()), GlConst.toGl(blend.color().destFactor()),
                GlConst.toGl(blend.alpha().sourceFactor()), GlConst.toGl(blend.alpha().destFactor()));
        }
        else
        {
            GlStateManager._disableBlend();
        }
    }

    /** Owns an uploaded vertex buffer; the source MeshData may be released immediately. */
    public static final class Mesh implements AutoCloseable
    {
        private final MeshData.DrawState parameters;
        private int buffer;

        private Mesh(MeshData built)
        {
            this.parameters = built.drawState();
            try (RenderPassState state = new RenderPassState())
            {
                this.buffer = GL15.glGenBuffers();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.buffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, built.vertexBuffer(), GL15.GL_STATIC_DRAW);
            }
        }

        @Override
        public void close()
        {
            if (this.buffer != 0)
            {
                GL15.glDeleteBuffers(this.buffer);
            }
            this.buffer = 0;
        }
    }

    public static Mesh upload(MeshData buffer)
    {
        try (buffer)
        {
            return new Mesh(buffer);
        }
    }

    /** Draws retained geometry without re-uploading vertices or changing the render target. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, GlProgram shader, Matrix4f modelView)
    {
        draw(mesh, pipeline, shader, modelView, null);
    }

    /** Retained layer geometry keeps the layer's atlas sampler as well as its texture. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, GlProgram shader, Matrix4f modelView, RenderType layer)
    {
        draw(mesh, pipeline, shader, modelView, layer, null);
    }

    /**
     * @param runs for a mesh of quads, the order they are drawn in: the first vertex of each group and how many it has, one group after another. {@code null} leaves them in the one they have
     */
    public static void draw(Mesh mesh, RenderPipeline pipeline, GlProgram shader, Matrix4f modelView, RenderType layer, int[] runs)
    {
        if (mesh.buffer == 0 || shader == null || shader.getProgramId() <= 0)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, modelView))
        {
            if (layer != null)
            {
                scope.bindLayerTexture(layer);
            }

            int vao = GL30.glGenVertexArrays();
            try
            {
                GL30.glBindVertexArray(vao);
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, mesh.buffer);
                bindAttributes(shader, mesh.parameters.format());

                if (runs == null)
                {
                    drawElements(mesh.parameters);
                }
                else
                {
                    drawRuns(runs);
                }
            }
            finally
            {
                GL30.glDeleteVertexArrays(vao);
            }
        }
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GpuProgram shader)
    {
        draw(buffer, pipeline, Programs.vanilla(shader));
    }

    public static void draw(MeshData buffer, RenderPipeline pipeline, GpuProgram shader, boolean preserveBlend)
    {
        draw(buffer, pipeline, Programs.vanilla(shader), preserveBlend);
    }

    public static void draw(Mesh mesh, RenderPipeline pipeline, GpuProgram shader, Matrix4f modelView)
    {
        draw(mesh, pipeline, Programs.vanilla(shader), modelView);
    }

    public static void draw(Mesh mesh, RenderPipeline pipeline, GpuProgram shader, Matrix4f modelView, RenderType layer)
    {
        draw(mesh, pipeline, Programs.vanilla(shader), modelView, layer);
    }

    public static void draw(Mesh mesh, RenderPipeline pipeline, GpuProgram shader, Matrix4f modelView, RenderType layer, int[] runs)
    {
        draw(mesh, pipeline, Programs.vanilla(shader), modelView, layer, runs);
    }

    private static void drawRuns(int[] runs)
    {
        int vertices = 0;

        for (int run = 1; run < runs.length; run += 2)
        {
            vertices += runs[run];
        }

        IntBuffer indices = MemoryUtil.memAllocInt(vertices / 4 * QUAD.length);
        int buffer = GL15.glGenBuffers();
        int[] glintBlend = GlintModelPass.beforeDraw();

        try
        {
            for (int run = 0; run < runs.length; run += 2)
            {
                for (int quad = runs[run]; quad < runs[run] + runs[run + 1]; quad += 4)
                {
                    for (int corner : QUAD)
                    {
                        indices.put(quad + corner);
                    }
                }
            }

            indices.flip();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, buffer);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STREAM_DRAW);
            GL11.glDrawElements(GL11.GL_TRIANGLES, indices.limit(), GL11.GL_UNSIGNED_INT, 0L);
        }
        finally
        {
            GlintModelPass.afterDraw(glintBlend);
            GL15.glDeleteBuffers(buffer);
            MemoryUtil.memFree(indices);
        }
    }

    private static void bindAttributes(GlProgram shader, VertexFormat format)
    {
        for (VertexFormatElement element : format.getElements())
        {
            int index = GL20.glGetAttribLocation(shader.getProgramId(), element.name());
            if (index < 0)
            {
                /* Iris rewrites vanilla attribute names in shader-pack programs. */
                index = GL20.glGetAttribLocation(shader.getProgramId(), "iris_" + element.name());
            }
            if (index < 0)
            {
                continue;
            }
            GpuFormat gpuFormat = element.format();
            int type = GlConst.toGlType(gpuFormat);
            int externalId = GlConst.toGlExternalId(gpuFormat);
            if (GlConst.isGlFormatInteger(externalId))
            {
                GL30.glVertexAttribIPointer(index, gpuFormat.componentCount(), type, format.getVertexSize(), element.offset());
            }
            else
            {
                boolean normalized = GlConst.isFormatNormalized(gpuFormat);
                GL20.glVertexAttribPointer(index, gpuFormat.componentCount(), type, normalized, format.getVertexSize(), element.offset());
            }
            GL20.glEnableVertexAttribArray(index);
        }

        int place = GL20.glGetAttribLocation(shader.getProgramId(), HoleSourcePatch.PLACE);

        VertexFormatElement slot = place < 0 ? null : HoleSources.placeOf(format);

        if (slot != null)
        {
            /* The place of the holes, which goes where the overlay does (or the light, for a text) */
            GL30.glVertexAttribIPointer(place, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), slot.offset());
            GL20.glEnableVertexAttribArray(place);
        }
    }

    private static void drawElements(MeshData.DrawState parameters)
    {
        int[] glintBlend = GlintModelPass.beforeDraw();
        try
        {
            VertexFormat.Mode mode = parameters.primitiveTopology();
            if (mode == VertexFormat.Mode.QUADS || mode == VertexFormat.Mode.LINES)
            {
                RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(mode);
                int id = ((GlGpuBufferAccessor) indices.getBuffer(parameters.indexCount())).bbs$getId();
                GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, id);
                GL11.glDrawElements(GL11.GL_TRIANGLES, parameters.indexCount(), indices.type() == IndexType.SHORT ? GL11.GL_UNSIGNED_SHORT : GL11.GL_UNSIGNED_INT, 0L);
            }
            else
            {
                int primitive = switch (mode)
                {
                    case DEBUG_LINES -> GL11.GL_LINES;
                    case DEBUG_LINE_STRIP -> GL11.GL_LINE_STRIP;
                    case TRIANGLE_STRIP -> GL11.GL_TRIANGLE_STRIP;
                    case TRIANGLE_FAN -> GL11.GL_TRIANGLE_FAN;
                    case POINTS -> GL11.GL_POINTS;
                    default -> GL11.GL_TRIANGLES;
                };
                GL11.glDrawArrays(primitive, 0, parameters.vertexCount());
            }
        }
        finally
        {
            GlintModelPass.afterDraw(glintBlend);
        }
    }
}

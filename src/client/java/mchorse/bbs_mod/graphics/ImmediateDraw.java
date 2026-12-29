package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.effects.glint.render.GlintModelPass;
import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.RenderLayer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.opengl.GlConst;
import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

import java.nio.IntBuffer;

/** Immediate BBS geometry keeps the caller's framebuffer, viewport and texture bindings. */
public final class ImmediateDraw
{
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};

    public static void draw(BuiltBuffer buffer, RenderPipeline pipeline)
    {
        draw(buffer, pipeline, BBSRendering.getImmediateProgram(pipeline));
    }

    public static void draw(BuiltBuffer buffer, RenderPipeline pipeline, ShaderProgram shader)
    {
        draw(buffer, pipeline, shader, false);
    }

    public static void draw(BuiltBuffer buffer, RenderPipeline pipeline, ShaderProgram shader, boolean preserveBlend)
    {
        try (buffer)
        {
            if (shader == null || shader == ShaderProgram.INVALID)
            {
                return;
            }
            try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f(RenderSystem.getModelViewMatrix()), buffer.getDrawParameters().format().getElements().contains(VertexFormatElement.UV2)))
            {
                int normal = GL20.glGetUniformLocation(shader.getGlRef(), "NormalMat");
                if (normal >= 0)
                {
                    GL20.glUniformMatrix3fv(normal, false, new float[] {1F, 0F, 0F, 0F, 1F, 0F, 0F, 0F, 1F});
                }
                if (!preserveBlend && pipeline.getBlendFunction().isPresent() && !StencilFormFramebuffer.isPickPassActive())
                {
                    BlendFunction blend = pipeline.getBlendFunction().get();
                    GlStateManager._enableBlend();
                    GlStateManager._blendFuncSeparate(
                        GlConst.toGl(blend.sourceColor()), GlConst.toGl(blend.destColor()),
                        GlConst.toGl(blend.sourceAlpha()), GlConst.toGl(blend.destAlpha()));
                }
                else if (!preserveBlend)
                {
                    GlStateManager._disableBlend();
                }
                BuiltBuffer.DrawParameters parameters = buffer.getDrawParameters();
                VertexFormat format = parameters.format();
                int vao = GL30.glGenVertexArrays();
                try
                {
                    GL30.glBindVertexArray(vao);
                    int vertexBuffer = ((GlGpuBufferAccessor) format.uploadImmediateVertexBuffer(buffer.getBuffer())).bbs$getId();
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
    }

    /** Owns an uploaded vertex buffer; the source BuiltBuffer may be released immediately. */
    public static final class Mesh implements AutoCloseable
    {
        private final BuiltBuffer.DrawParameters parameters;
        private int buffer;

        private Mesh(BuiltBuffer built)
        {
            this.parameters = built.getDrawParameters();
            try (RenderPassState state = new RenderPassState())
            {
                this.buffer = GL15.glGenBuffers();
                GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.buffer);
                GL15.glBufferData(GL15.GL_ARRAY_BUFFER, built.getBuffer(), GL15.GL_STATIC_DRAW);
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

    public static Mesh upload(BuiltBuffer buffer)
    {
        try (buffer)
        {
            return new Mesh(buffer);
        }
    }

    /** Draws retained geometry without re-uploading vertices or changing the render target. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, ShaderProgram shader, Matrix4f modelView)
    {
        draw(mesh, pipeline, shader, modelView, null);
    }

    /** Retained layer geometry keeps the layer's atlas sampler as well as its texture. */
    public static void draw(Mesh mesh, RenderPipeline pipeline, ShaderProgram shader, Matrix4f modelView, RenderLayer layer)
    {
        draw(mesh, pipeline, shader, modelView, layer, null);
    }

    /**
     * @param runs for a mesh of quads, the order they are drawn in: the first vertex of each group and how many it has, one group after another. {@code null} leaves them in the one they have
     */
    public static void draw(Mesh mesh, RenderPipeline pipeline, ShaderProgram shader, Matrix4f modelView, RenderLayer layer, int[] runs)
    {
        if (mesh.buffer == 0 || shader == null || shader == ShaderProgram.INVALID)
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

    private static void bindAttributes(ShaderProgram shader, VertexFormat format)
    {
        for (VertexFormatElement element : format.getElements())
        {
            int index = GL20.glGetAttribLocation(shader.getGlRef(), format.getElementName(element));
            if (index < 0)
            {
                /* Iris rewrites vanilla attribute names in shader-pack programs. */
                index = GL20.glGetAttribLocation(shader.getGlRef(), "iris_" + format.getElementName(element));
            }
            if (index < 0)
            {
                continue;
            }
            int type = GlConst.toGl(element.type());
            if (element.usage() == VertexFormatElement.Usage.UV && element.type() != VertexFormatElement.Type.FLOAT)
            {
                GL30.glVertexAttribIPointer(index, element.count(), type, format.getVertexSize(), format.getOffset(element));
            }
            else
            {
                boolean normalized = element.usage() == VertexFormatElement.Usage.COLOR || element.usage() == VertexFormatElement.Usage.NORMAL;
                GL20.glVertexAttribPointer(index, element.count(), type, normalized, format.getVertexSize(), format.getOffset(element));
            }
            GL20.glEnableVertexAttribArray(index);
        }

        int place = GL20.glGetAttribLocation(shader.getGlRef(), HoleSourcePatch.PLACE);

        if (place >= 0 && (format.contains(VertexFormatElement.UV1) || format.contains(VertexFormatElement.UV2)))
        {
            /* The place of the holes, which goes where the overlay does (or the light, for a text) */
            VertexFormatElement element = format.contains(VertexFormatElement.UV1) ? VertexFormatElement.UV1 : VertexFormatElement.UV2;

            GL30.glVertexAttribIPointer(place, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), format.getOffset(element));
            GL20.glEnableVertexAttribArray(place);
        }
    }

    private static void drawElements(BuiltBuffer.DrawParameters parameters)
    {
        int[] glintBlend = GlintModelPass.beforeDraw();
        try
        {
            VertexFormat.DrawMode mode = parameters.mode();
            if (mode == VertexFormat.DrawMode.QUADS || mode == VertexFormat.DrawMode.LINES)
            {
                RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(mode);
                int id = ((GlGpuBufferAccessor) indices.getIndexBuffer(parameters.indexCount())).bbs$getId();
                GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, id);
                GL11.glDrawElements(GL11.GL_TRIANGLES, parameters.indexCount(), indices.getIndexType() == VertexFormat.IndexType.SHORT ? GL11.GL_UNSIGNED_SHORT : GL11.GL_UNSIGNED_INT, 0L);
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

package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlProgram;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/** Draws a layer's existing vertices into the mask without consuming its MeshData. */
final class OutlineLayerCapture implements AutoCloseable
{
    private int vao;
    private int vertices;
    private int ebo;
    private int eboCapacity;

    void draw(MeshData buffer, VertexFormat format, GlProgram shader)
    {
        MeshData.DrawState parameters = buffer.drawState();

        VertexFormatElement pos = format.getElement("Position");
        VertexFormatElement uv0 = format.getElement("UV0");

        if (pos == null || uv0 == null)
        {
            return;
        }

        if (!GlState.isOpenGl())
        {
            this.drawRenderPearl(buffer, format, parameters, pos, uv0, format.getElement("Color"), shader);

            return;
        }

        if (this.vao == 0)
        {
            this.vao = GL30.glGenVertexArrays();
            this.vertices = GL15.glGenBuffers();
        }

        GL30.glBindVertexArray(this.vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertices);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer.vertexBuffer(), GL15.GL_STREAM_DRAW);
        this.attribute(format, pos, 0, 3, GL11.GL_FLOAT, false);
        this.attribute(format, uv0, 2, 2, GL11.GL_FLOAT, false);

        VertexFormatElement color = format.getElement("Color");
        if (color != null)
        {
            this.attribute(format, color, 1, 4, GL11.GL_UNSIGNED_BYTE, true);
        }
        else
        {
            GL20.glDisableVertexAttribArray(1);
            GL20.glVertexAttrib4f(1, 1F, 1F, 1F, 1F);
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f(BBSRendering.getModelViewMatrix()), false))
        {
            ModelVAORenderer.setupUniforms(new PoseStack(), shader);
            if (parameters.primitiveTopology() == PrimitiveTopology.QUADS)
            {
                this.ensureEbo(parameters.indexCount());
                GL11.glDrawElements(GL11.GL_TRIANGLES, parameters.indexCount(), GL11.GL_UNSIGNED_INT, 0L);
            }
            else
            {
                GL11.glDrawArrays(toGlMode(parameters.primitiveTopology()), 0, parameters.vertexCount());
            }
        }
    }

    private static int toGlMode(PrimitiveTopology mode)
    {
        return switch (mode) {
            case LINES, DEBUG_LINES -> GL11.GL_LINES;
            case DEBUG_LINE_STRIP -> GL11.GL_LINE_STRIP;
            case POINTS -> GL11.GL_POINTS;
            case TRIANGLES, QUADS -> GL11.GL_TRIANGLES;
            case TRIANGLE_STRIP -> GL11.GL_TRIANGLE_STRIP;
            case TRIANGLE_FAN -> GL11.GL_TRIANGLE_FAN;
        };
    }

    private void ensureEbo(int indexCount)
    {
        if (this.ebo == 0)
        {
            this.ebo = GL15.glGenBuffers();
        }

        if (this.eboCapacity < indexCount)
        {
            int quadCount = indexCount / 6;
            int capacity = quadCount * 6;
            IntBuffer indices = BufferUtils.createIntBuffer(capacity);

            for (int i = 0; i < quadCount; i++)
            {
                int base = i * 4;
                indices.put(base + 0);
                indices.put(base + 1);
                indices.put(base + 2);
                indices.put(base + 2);
                indices.put(base + 3);
                indices.put(base + 0);
            }

            indices.flip();
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.ebo);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STATIC_DRAW);
            this.eboCapacity = capacity;
        }
        else
        {
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, this.ebo);
        }
    }

    private void attribute(VertexFormat format, VertexFormatElement element, int index, int count, int type, boolean normalized)
    {
        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, count, type, normalized, format.getVertexSize(), element.offset());
    }

    private void drawRenderPearl(MeshData buffer, VertexFormat format, MeshData.DrawState parameters,
        VertexFormatElement pos, VertexFormatElement uv0, VertexFormatElement color, GlProgram shader)
    {
        int vertexCount = parameters.vertexCount();

        if (vertexCount <= 0)
        {
            return;
        }

        ByteBuffer raw = buffer.vertexBuffer();

        if (raw == null)
        {
            return;
        }

        int stride = format.getVertexSize();
        int base = raw.position();
        int posOff = pos.offset();
        int uvOff = uv0.offset();
        int colorOff = color != null ? color.offset() : -1;
        PrimitiveTopology topology = parameters.primitiveTopology();
        BufferBuilder builder = Tesselator.getInstance().begin(topology, DefaultVertexFormat.ENTITY);

        for (int i = 0; i < vertexCount; i++)
        {
            int offset = base + i * stride;
            float x = raw.getFloat(offset + posOff);
            float y = raw.getFloat(offset + posOff + 4);
            float z = raw.getFloat(offset + posOff + 8);
            float u = raw.getFloat(offset + uvOff);
            float v = raw.getFloat(offset + uvOff + 4);
            int r = colorOff >= 0 ? raw.get(offset + colorOff) & 255 : 255;
            int g = colorOff >= 0 ? raw.get(offset + colorOff + 1) & 255 : 255;
            int b = colorOff >= 0 ? raw.get(offset + colorOff + 2) & 255 : 255;
            int a = colorOff >= 0 ? raw.get(offset + colorOff + 3) & 255 : 255;

            builder.addVertex(x, y, z)
                .setColor(r, g, b, a)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(0F, 1F, 0F);
        }

        MeshData built = builder.build();

        if (built == null)
        {
            return;
        }

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f(BBSRendering.getModelViewMatrix()), false))
        {
            ModelVAORenderer.setupUniforms(new PoseStack(), shader);
            ImmediateDraw.draw(built, BBSShaders.outlineMaskPipeline, shader, true);
        }
    }

    @Override
    public void close()
    {
        if (!GlState.isOpenGl())
        {
            this.vao = 0;
            this.vertices = 0;
            this.ebo = 0;
            this.eboCapacity = 0;

            return;
        }

        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
            GL15.glDeleteBuffers(this.vertices);
            this.vao = 0;
            this.vertices = 0;
        }

        if (this.ebo != 0)
        {
            GL15.glDeleteBuffers(this.ebo);
            this.ebo = 0;
            this.eboCapacity = 0;
        }
    }
}

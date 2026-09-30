package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Draws a layer's existing vertices into the mask without consuming its BuiltBuffer. */
final class OutlineLayerCapture implements AutoCloseable
{
    private int vao;
    private int vertices;

    void draw(BufferBuilder.BuiltBuffer buffer, ShaderProgram shader)
    {
        BufferBuilder.DrawParameters parameters = buffer.getParameters();
        VertexFormat format = parameters.format();

        if (!format.getElements().contains(VertexFormats.POSITION_ELEMENT) || !format.getElements().contains(VertexFormats.TEXTURE_ELEMENT))
        {
            return;
        }

        if (this.vao == 0)
        {
            this.vao = GL30.glGenVertexArrays();
            this.vertices = GL15.glGenBuffers();
        }

        GL30.glBindVertexArray(this.vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.vertices);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer.getVertexBuffer(), GL15.GL_STREAM_DRAW);
        this.attribute(format, VertexFormats.POSITION_ELEMENT, 0, 3, GL11.GL_FLOAT, false);
        this.attribute(format, VertexFormats.TEXTURE_ELEMENT, 2, 2, GL11.GL_FLOAT, false);

        if (format.getElements().contains(VertexFormats.COLOR_ELEMENT))
        {
            this.attribute(format, VertexFormats.COLOR_ELEMENT, 1, 4, GL11.GL_UNSIGNED_BYTE, true);
        }
        else
        {
            GL20.glDisableVertexAttribArray(1);
            GL20.glVertexAttrib4f(1, 1F, 1F, 1F, 1F);
        }

        RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(parameters.mode());
        indices.bindAndGrow(parameters.indexCount());
        ModelVAORenderer.setupUniforms(new MatrixStack(), shader);
        shader.bind();

        try
        {
            GL11.glDrawElements(parameters.mode().glMode, parameters.indexCount(), indices.getIndexType().glType, 0L);
        }
        finally
        {
            shader.unbind();
        }
    }

    private void attribute(VertexFormat format, VertexFormatElement element, int index, int count, int type, boolean normalized)
    {
        int elementIndex = format.getElements().indexOf(element);

        if (elementIndex < 0)
        {
            return;
        }

        int offset = 0;

        for (int i = 0; i < elementIndex; i++)
        {
            offset += format.getElements().get(i).getByteLength();
        }

        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, count, type, normalized, format.getVertexSizeByte(), offset);
    }

    @Override
    public void close()
    {
        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
            GL15.glDeleteBuffers(this.vertices);
            this.vao = 0;
            this.vertices = 0;
        }
    }
}

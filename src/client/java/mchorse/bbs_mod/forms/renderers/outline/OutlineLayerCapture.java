package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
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

    void draw(BuiltBuffer buffer, ShaderProgram shader)
    {
        BuiltBuffer.DrawParameters parameters = buffer.getDrawParameters();
        VertexFormat format = parameters.format();

        if (!format.has(VertexFormatElement.POSITION) || !format.has(VertexFormatElement.UV_0))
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
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer.getBuffer(), GL15.GL_STREAM_DRAW);
        this.attribute(format, VertexFormatElement.POSITION, 0, 3, GL11.GL_FLOAT, false);
        this.attribute(format, VertexFormatElement.UV_0, 2, 2, GL11.GL_FLOAT, false);

        if (format.has(VertexFormatElement.COLOR))
        {
            this.attribute(format, VertexFormatElement.COLOR, 1, 4, GL11.GL_UNSIGNED_BYTE, true);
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
        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, count, type, normalized, format.getVertexSizeByte(), format.getOffset(element));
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

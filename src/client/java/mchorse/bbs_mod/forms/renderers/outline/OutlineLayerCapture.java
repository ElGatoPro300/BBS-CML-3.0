package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.rendering.VertexOffsets;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;

import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormatElement;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;

/** Draws a layer's existing vertices into the mask without consuming its BuiltBuffer. */
final class OutlineLayerCapture implements AutoCloseable
{
    private int vao;
    private int vertices;
    private int marks;
    /** Two shorts a vertex: the marks of the buffer that is drawn. */
    private ByteBuffer markData;

    void draw(BufferBuilder.BuiltBuffer buffer, ShaderProgram shader)
    {
        this.draw(buffer, shader, null, null);
    }

    /**
     * @param quads the mark of the cube of every quad of the buffer, or {@code null} when it has none
     * @param holes what is left out of it, which its vertices say in their overlay (in their light, for a text), or {@code null}
     */
    void draw(BufferBuilder.BuiltBuffer buffer, ShaderProgram shader, int[] quads, Holes holes)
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
            this.marks = GL15.glGenBuffers();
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

        boolean holed = holes != null && Holes.areSupportedBy(shader) && this.places(format);

        this.marks(quads);

        RenderSystem.ShapeIndexBuffer indices = RenderSystem.getSequentialBuffer(parameters.mode());
        indices.bindAndGrow(parameters.indexCount());
        ModelVAORenderer.setupUniforms(new MatrixStack(), shader);
        if (holed)
        {
            holes.begin(shader, OverlayTexture.DEFAULT_UV);
        }

        shader.bind();

        try
        {
            GL11.glDrawElements(parameters.mode().glMode, parameters.indexCount(), indices.getIndexType().glType, 0L);
        }
        finally
        {
            shader.unbind();

            if (holed)
            {
                holes.finish();
            }

            GL20.glDisableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        }
    }

    /** Gives the places of the holes from where the vertices have them. @return whether they have them */
    private boolean places(VertexFormat format)
    {
        VertexFormatElement element = format.getElements().contains(VertexFormats.OVERLAY_ELEMENT) ? VertexFormats.OVERLAY_ELEMENT : VertexFormats.LIGHT_ELEMENT;

        if (!format.getElements().contains(element))
        {
            return false;
        }

        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSizeByte(), VertexOffsets.of(format, element));

        return true;
    }

    /** The marks go in the slot of the overlay, which the program of the mask has no use for. */
    private void marks(int[] quads)
    {
        if (quads == null)
        {
            GL20.glDisableVertexAttribArray(Attributes.OVERLAY_UV);
            GL30.glVertexAttribI2i(Attributes.OVERLAY_UV, 0, 0);

            return;
        }

        int size = quads.length * 16;

        if (this.markData == null || this.markData.capacity() < size)
        {
            this.markData = BufferUtils.createByteBuffer(Math.max(size, 4096));
        }

        this.markData.clear();

        for (int mark : quads)
        {
            int parts = mark & 0x7FFF | (mark >>> 15 & 0x7FFF) << 16;

            this.markData.putInt(parts).putInt(parts).putInt(parts).putInt(parts);
        }

        this.markData.flip();
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, this.marks);
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, this.markData, GL15.GL_STREAM_DRAW);
        GL20.glEnableVertexAttribArray(Attributes.OVERLAY_UV);
        GL30.glVertexAttribIPointer(Attributes.OVERLAY_UV, 2, GL11.GL_SHORT, 0, 0L);
    }

    private void attribute(VertexFormat format, VertexFormatElement element, int index, int count, int type, boolean normalized)
    {
        int offset = VertexOffsets.of(format, element);

        if (offset < 0)
        {
            return;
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
            GL15.glDeleteBuffers(this.marks);
            this.vao = 0;
            this.vertices = 0;
            this.marks = 0;
        }
    }
}

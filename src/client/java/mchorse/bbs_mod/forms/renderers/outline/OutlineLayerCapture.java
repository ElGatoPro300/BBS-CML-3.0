package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.rendering.VertexOffsets;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;

import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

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

    void draw(BufferBuilder.RenderedBuffer buffer, ShaderInstance shader)
    {
        this.draw(buffer, shader, null, null);
    }

    /**
     * @param quads the mark of the cube of every quad of the buffer, or {@code null} when it has none
     * @param holes what is left out of it, which its vertices say in their overlay (in their light, for a text), or {@code null}
     */
    void draw(BufferBuilder.RenderedBuffer buffer, ShaderInstance shader, int[] quads, Holes holes)
    {
        BufferBuilder.DrawState parameters = buffer.drawState();
        VertexFormat format = parameters.format();

        if (!format.getElements().contains(DefaultVertexFormat.ELEMENT_POSITION) || !format.getElements().contains(DefaultVertexFormat.ELEMENT_UV0))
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
        GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buffer.vertexBuffer(), GL15.GL_STREAM_DRAW);
        this.attribute(format, DefaultVertexFormat.ELEMENT_POSITION, 0, 3, GL11.GL_FLOAT, false);
        this.attribute(format, DefaultVertexFormat.ELEMENT_UV0, 2, 2, GL11.GL_FLOAT, false);

        if (format.getElements().contains(DefaultVertexFormat.ELEMENT_COLOR))
        {
            this.attribute(format, DefaultVertexFormat.ELEMENT_COLOR, 1, 4, GL11.GL_UNSIGNED_BYTE, true);
        }
        else
        {
            GL20.glDisableVertexAttribArray(1);
            GL20.glVertexAttrib4f(1, 1F, 1F, 1F, 1F);
        }

        boolean holed = holes != null && Holes.areSupportedBy(shader) && this.places(format);

        this.marks(quads);

        RenderSystem.AutoStorageIndexBuffer indices = RenderSystem.getSequentialBuffer(parameters.mode());
        indices.bind(parameters.indexCount());
        ModelVAORenderer.setupUniforms(new PoseStack(), shader);
        if (holed)
        {
            holes.begin(shader, OverlayTexture.NO_OVERLAY);
        }

        shader.apply();

        try
        {
            GL11.glDrawElements(parameters.mode().asGLMode, parameters.indexCount(), indices.type().asGLType, 0L);
        }
        finally
        {
            shader.clear();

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
        VertexFormatElement element = format.getElements().contains(DefaultVertexFormat.ELEMENT_UV1) ? DefaultVertexFormat.ELEMENT_UV1 : DefaultVertexFormat.ELEMENT_UV2;

        if (!format.getElements().contains(element))
        {
            return false;
        }

        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), VertexOffsets.of(format, element));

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
        GL20.glVertexAttribPointer(index, count, type, normalized, format.getVertexSize(), offset);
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

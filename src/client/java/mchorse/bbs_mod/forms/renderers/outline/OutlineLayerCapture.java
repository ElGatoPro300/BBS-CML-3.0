package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.rendering.holes.HoleSourcePatch;
import mchorse.bbs_mod.client.rendering.holes.HoleSources;
import mchorse.bbs_mod.client.rendering.holes.Holes;
import mchorse.bbs_mod.cubic.render.vao.Attributes;
import mchorse.bbs_mod.cubic.render.vao.ModelVAORenderer;
import mchorse.bbs_mod.graphics.ShaderDrawScope;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.api.vertex.VertexFormatElement;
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
    private int marks;
    /** Two shorts a vertex: the marks of the buffer that is drawn. */
    private ByteBuffer markData;

    void draw(MeshData buffer, GlProgram shader)
    {
        this.draw(buffer, shader, null, null);
    }

    /**
     * @param quads the mark of the cube of every quad of the buffer, or {@code null} when it has none
     * @param holes what is left out of it, which its vertices say in their overlay (in their light, for a text), or {@code null}
     */
    void draw(MeshData buffer, GlProgram shader, int[] quads, Holes holes)
    {
        MeshData.DrawState parameters = buffer.drawState();
        VertexFormat format = parameters.format();

        VertexFormatElement pos = format.getElement("Position");
        VertexFormatElement uv0 = format.getElement("UV0");

        if (pos == null || uv0 == null)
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

        boolean holed = holes != null && Holes.areSupportedBy(shader) && this.places(format);

        this.marks(quads);

        try (ShaderDrawScope scope = new ShaderDrawScope(shader, new Matrix4f(BBSRendering.getModelViewMatrix()), false))
        {
            ModelVAORenderer.setupUniforms(new PoseStack(), shader);

            if (holed)
            {
                holes.begin(shader, OverlayTexture.NO_OVERLAY);
            }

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
        finally
        {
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
        VertexFormatElement element = HoleSources.placeOf(format);

        if (element == null)
        {
            return false;
        }

        GL20.glEnableVertexAttribArray(HoleSourcePatch.PLACE_LOCATION);
        GL30.glVertexAttribIPointer(HoleSourcePatch.PLACE_LOCATION, 2, GL11.GL_UNSIGNED_SHORT, format.getVertexSize(), element.offset());

        return true;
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
        GL20.glEnableVertexAttribArray(index);
        GL20.glVertexAttribPointer(index, count, type, normalized, format.getVertexSize(), element.offset());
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

        if (this.ebo != 0)
        {
            GL15.glDeleteBuffers(this.ebo);
            this.ebo = 0;
            this.eboCapacity = 0;
        }
    }
}

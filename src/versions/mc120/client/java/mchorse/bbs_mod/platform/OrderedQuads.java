package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.mixin.client.VertexBufferAccessor;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** Draws the quads of a buffer in another order than the one they were written in. */
public final class OrderedQuads
{
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};

    /** The indices of the draw in course. */
    private static int orderBuffer;

    private OrderedQuads()
    {}

    /**
     * Draws a bound buffer with its faces in another order.
     *
     * @param runs     the first vertex of each group of faces and how many it has, one group after another
     * @param indices  the ones of all of those faces, which can be fewer than the buffer has
     * @param vertices how many the buffer has
     */
    public static void draw(VertexBuffer buffer, int[] runs, int indices, int vertices, Matrix4f modelView, GpuProgram program)
    {
        drawInOrder(buffer, runs, indices, () -> buffer.drawWithShader(modelView, RenderSystem.getProjectionMatrix(), Programs.vanilla(program)));
    }

    private static void drawInOrder(VertexBuffer buffer, int[] runs, int count, Runnable draw)
    {
        /* The buffer draws with the type of the indices the game shares between all the quads */
        boolean shorts = RenderSystem.getSequentialBuffer(VertexFormat.Mode.QUADS).type() == VertexFormat.IndexType.SHORT;
        ByteBuffer indices = MemoryUtil.memAlloc(count * (shorts ? Short.BYTES : Integer.BYTES));
        int shared = GL11.glGetInteger(GL15.GL_ELEMENT_ARRAY_BUFFER_BINDING);
        VertexBufferAccessor counted = (VertexBufferAccessor) buffer;
        int whole = counted.bbs$getIndexCount();

        try
        {
            for (int run = 0; run < runs.length; run += 2)
            {
                for (int quad = runs[run]; quad < runs[run] + runs[run + 1]; quad += 4)
                {
                    for (int corner : QUAD)
                    {
                        if (shorts)
                        {
                            indices.putShort((short) (quad + corner));
                        }
                        else
                        {
                            indices.putInt(quad + corner);
                        }
                    }
                }
            }

            indices.flip();

            if (orderBuffer == 0)
            {
                orderBuffer = GL15.glGenBuffers();
            }

            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, orderBuffer);
            GL15.glBufferData(GL15.GL_ELEMENT_ARRAY_BUFFER, indices, GL15.GL_STREAM_DRAW);
            counted.bbs$setIndexCount(count);
            draw.run();
        }
        finally
        {
            /* The indices are a part of what the buffer remembers, and it is drawn without an order too */
            counted.bbs$setIndexCount(whole);
            GL15.glBindBuffer(GL15.GL_ELEMENT_ARRAY_BUFFER, shared);
            MemoryUtil.memFree(indices);
        }
    }
}

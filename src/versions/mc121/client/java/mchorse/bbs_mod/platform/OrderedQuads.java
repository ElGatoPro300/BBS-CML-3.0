package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.DrawLook;
import mchorse.bbs_mod.graphics.GpuProgram;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

import org.lwjgl.system.MemoryUtil;

/** Draws the quads of a buffer in another order than the one they were written in. */
public final class OrderedQuads
{
    private static final int[] QUAD = {0, 1, 2, 2, 3, 0};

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
        /* As the buffer draws itself, with the faces that are asked for and not all it has */
        order(buffer, runs, indices, vertices);
        ShaderUniforms.setDefaults(program, VertexFormat.Mode.QUADS, modelView, DrawLook.getProjection());
        program.bbs$bind();
        RenderSystem.drawElements(VertexFormat.Mode.QUADS.asGLMode, indices, VertexFormat.IndexType.least(vertices).asGLType);
        program.bbs$unbind();
    }

    private static void order(VertexBuffer buffer, int[] runs, int indices, int vertices)
    {
        VertexFormat.IndexType type = VertexFormat.IndexType.least(vertices);
        int bytes = indices * type.bytes;

        try (ByteBufferBuilder allocator = new ByteBufferBuilder(bytes))
        {
            long at = allocator.reserve(bytes);

            for (int run = 0; run < runs.length; run += 2)
            {
                for (int quad = runs[run]; quad < runs[run] + runs[run + 1]; quad += 4)
                {
                    for (int corner : QUAD)
                    {
                        if (type == VertexFormat.IndexType.SHORT)
                        {
                            MemoryUtil.memPutShort(at, (short) (quad + corner));
                        }
                        else
                        {
                            MemoryUtil.memPutInt(at, quad + corner);
                        }

                        at += type.bytes;
                    }
                }
            }

            buffer.uploadIndexBuffer(allocator.build());
        }
    }
}

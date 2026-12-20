package mchorse.bbs_mod.graphics;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.IndexType;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * Front-face culling on the backends whose pipelines only cull back faces: the triangles are drawn with the opposite
 * winding, so the faces that point toward the camera become the culled ones. {@link GlState#_cullFace} with
 * {@code GL_FRONT} asks for it, as it does on OpenGL.
 */
public final class FrontFaceWinding
{
    private FrontFaceWinding()
    {}

    /** Whether a draw with this pipeline has to turn its winding: front faces asked and the pipeline culls. */
    public static boolean active(RenderPipeline pipeline)
    {
        return !GlState.isOpenGl()
            && pipeline != null
            && pipeline.isCull()
            && GlState.isCullEnabled()
            && !GlState.isForceDoubleSided()
            && GlState.isFrontFaceCulled();
    }

    /** Indices (int) of {@code vertexCount} vertices drawn as triangles, each one turned; null when they do not fit the ring. */
    public static GpuBufferSlice triangles(GpuDevice device, int vertexCount)
    {
        int triangles = vertexCount / 3;
        ByteBuffer indices = MemoryUtil.memAlloc(triangles * 3 * Integer.BYTES);

        try
        {
            for (int i = 0; i < triangles; i++)
            {
                int base = i * 3;

                indices.putInt(base).putInt(base + 2).putInt(base + 1);
            }

            indices.flip();

            return TransientBufferRing.uploadIndices(device, indices);
        }
        finally
        {
            MemoryUtil.memFree(indices);
        }
    }

    /** Indices (int) of quads as the sequential buffer of the game draws them ({@code 0 1 2, 2 3 0}), each triangle turned. */
    public static GpuBufferSlice quads(GpuDevice device, int indexCount)
    {
        int quads = indexCount / 6;
        ByteBuffer indices = MemoryUtil.memAlloc(quads * 6 * Integer.BYTES);

        try
        {
            for (int i = 0; i < quads; i++)
            {
                int base = i * 4;

                indices.putInt(base).putInt(base + 2).putInt(base + 1);
                indices.putInt(base + 2).putInt(base).putInt(base + 3);
            }

            indices.flip();

            return TransientBufferRing.uploadIndices(device, indices);
        }
        finally
        {
            MemoryUtil.memFree(indices);
        }
    }

    /** Turns the triangles of an index buffer in place (the second and third index of each one swap). */
    public static void reverse(ByteBuffer indices, IndexType type)
    {
        int start = indices.position();
        int bytes = type == IndexType.SHORT ? Short.BYTES : Integer.BYTES;
        int count = indices.remaining() / bytes / 3 * 3;

        for (int i = 0; i < count; i += 3)
        {
            int second = start + (i + 1) * bytes;
            int third = start + (i + 2) * bytes;

            if (type == IndexType.SHORT)
            {
                short value = indices.getShort(second);

                indices.putShort(second, indices.getShort(third));
                indices.putShort(third, value);
            }
            else
            {
                int value = indices.getInt(second);

                indices.putInt(second, indices.getInt(third));
                indices.putInt(third, value);
            }
        }
    }

    /** The first index of a slice of int indices. */
    public static int firstIndex(GpuBufferSlice slice)
    {
        return (int) (slice.offset() / Integer.BYTES);
    }
}

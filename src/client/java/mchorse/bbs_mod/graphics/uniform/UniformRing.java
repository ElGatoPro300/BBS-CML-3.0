package mchorse.bbs_mod.graphics.uniform;

import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL31;

import java.nio.ByteBuffer;

/**
 * Streams BBS uniform block contents into one shared uniform buffer.
 *
 * <p>Uploads go straight through OpenGL because render passes reject encoder writes
 * while they are open. Wrapping over data a queued draw still reads is safe: OpenGL
 * orders the buffer update after every previously issued command.</p>
 */
public final class UniformRing
{
    private static final long SIZE = 4L * 1024L * 1024L;

    private static GpuBuffer buffer;
    private static long cursor;
    private static int alignment;
    private static int generation;

    public static int generation()
    {
        return generation;
    }

    public static GpuBufferSlice upload(ByteBuffer data)
    {
        int length = data.remaining();

        if (buffer == null || buffer.isClosed())
        {
            buffer = RenderSystem.getDevice().createBuffer(() -> "BBS uniform blocks", GpuBuffer.USAGE_UNIFORM, SIZE);
            alignment = Math.max(16, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
            cursor = 0L;
            generation++;
        }

        long offset = (cursor + alignment - 1L) / alignment * alignment;

        if (offset + length > SIZE)
        {
            offset = 0L;
            generation++;
        }

        cursor = offset + length;

        int previous = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING);

        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, id(buffer));
        GL15.glBufferSubData(GL31.GL_UNIFORM_BUFFER, offset, data);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previous);

        return buffer.slice(offset, length);
    }

    public static int id(GpuBuffer buffer)
    {
        return ((GlGpuBufferAccessor) buffer).bbs$getId();
    }

    private UniformRing()
    {}
}

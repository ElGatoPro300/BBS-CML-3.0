package mchorse.bbs_mod.graphics.uniform;

import mchorse.bbs_mod.mixin.client.GlGpuBufferAccessor;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;

import java.nio.ByteBuffer;

/**
 * Streams BBS uniform block contents into a rotating ring of host-mapped uniform buffers.
 *
 * <p>Uses {@link GpuBuffer#map(long, long, boolean, boolean)} so uploads work on both
 * Vulkan and OpenGL without touching a command encoder (safe even while a render pass
 * is open) and without raw OpenGL buffer calls.</p>
 */
public final class UniformRing
{
    private static final long SIZE = 4L * 1024L * 1024L;
    private static final int RING_SLOTS = 3;

    private static final GpuBuffer[] BUFFERS = new GpuBuffer[RING_SLOTS];
    private static int slot;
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
        GpuBuffer current = ensureBuffer();
        long offset = (cursor + alignment - 1L) / alignment * alignment;

        if (offset + length > SIZE)
        {
            slot = (slot + 1) % RING_SLOTS;
            current = ensureBuffer();
            offset = 0L;
            generation++;
        }

        cursor = offset + length;

        try (GpuBufferSlice.MappedView mapped = current.map(offset, length, false, true))
        {
            mapped.data().put(data.duplicate());
        }

        return current.slice(offset, length);
    }

    private static GpuBuffer ensureBuffer()
    {
        GpuBuffer current = BUFFERS[slot];

        if (current == null || current.isClosed())
        {
            int index = slot;

            current = RenderSystem.getDevice().createBuffer(
                () -> "BBS uniform blocks #" + index,
                GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_HINT_CLIENT_STORAGE,
                SIZE
            );
            BUFFERS[slot] = current;
            alignment = Math.max(16, RenderSystem.getDevice().getDeviceInfo().limits().minUniformOffsetAlignment());
            cursor = 0L;
            generation++;
        }

        return current;
    }

    public static int id(GpuBuffer buffer)
    {
        return buffer instanceof GlGpuBufferAccessor accessor ? accessor.bbs$getId() : 0;
    }

    private UniformRing()
    {}
}

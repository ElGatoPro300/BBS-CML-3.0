package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.nio.ByteBuffer;

/**
 * Streams transient immediate-mode vertex and index data into rotating rings of host-mapped
 * {@link GpuBuffer}s, avoiding per-draw buffer creation and destruction on Vulkan and OpenGL.
 */
public final class TransientBufferRing
{
    private static final int RING_SLOTS = 3;
    private static final long ALIGNMENT = 16L;
    private static final long VERTEX_RING_SIZE = 8L * 1024L * 1024L;
    private static final long INDEX_RING_SIZE = 2L * 1024L * 1024L;

    private static final Ring VERTEX_RING = new Ring("BBS transient vertices", GpuBuffer.USAGE_VERTEX, VERTEX_RING_SIZE);
    private static final Ring INDEX_RING = new Ring("BBS transient indices", GpuBuffer.USAGE_INDEX, INDEX_RING_SIZE);

    public static GpuBufferSlice uploadVertices(GpuDevice device, ByteBuffer data)
    {
        return VERTEX_RING.upload(device, data);
    }

    public static GpuBufferSlice uploadIndices(GpuDevice device, ByteBuffer data)
    {
        return INDEX_RING.upload(device, data);
    }

    private TransientBufferRing()
    {}

    private static final class Ring
    {
        private final String label;
        private final int usage;
        private final long size;
        private final GpuBuffer[] buffers = new GpuBuffer[RING_SLOTS];
        private int slot;
        private long cursor;

        private Ring(String label, int usage, long size)
        {
            this.label = label;
            this.usage = usage;
            this.size = size;
        }

        private GpuBufferSlice upload(GpuDevice device, ByteBuffer data)
        {
            if (device == null || data == null)
            {
                return null;
            }

            int length = data.remaining();

            if (length <= 0 || length > this.size)
            {
                return null;
            }

            GpuBuffer current = this.ensureBuffer(device);
            long offset = (this.cursor + ALIGNMENT - 1L) / ALIGNMENT * ALIGNMENT;

            if (offset + length > this.size)
            {
                this.slot = (this.slot + 1) % RING_SLOTS;
                current = this.ensureBuffer(device);
                offset = 0L;
            }

            this.cursor = offset + length;

            try (GpuBufferSlice.MappedView mapped = current.map(offset, length, false, true))
            {
                mapped.data().put(data.duplicate());
            }

            return current.slice(offset, length);
        }

        private GpuBuffer ensureBuffer(GpuDevice device)
        {
            GpuBuffer current = this.buffers[this.slot];

            if (current == null || current.isClosed())
            {
                int index = this.slot;

                current = device.createBuffer(
                    () -> this.label + " #" + index,
                    this.usage | GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_HINT_CLIENT_STORAGE,
                    this.size
                );
                this.buffers[this.slot] = current;
                this.cursor = 0L;
            }

            return current;
        }
    }
}

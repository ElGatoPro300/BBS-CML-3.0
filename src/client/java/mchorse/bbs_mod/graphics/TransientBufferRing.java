package mchorse.bbs_mod.graphics;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Streams transient immediate-mode vertex and index data into per-frame pools of host-mapped
 * {@link GpuBuffer}s, avoiding per-draw buffer creation/destruction while never overwriting
 * data still referenced by recorded Vulkan command buffers in the current or in-flight frames.
 */
public final class TransientBufferRing
{
    private static final int FRAMES_IN_FLIGHT = 3;
    private static final int MAX_RETAINED_PER_FRAME = 2;
    private static final long ALIGNMENT = 16L;
    private static final long VERTEX_BUFFER_SIZE = 8L * 1024L * 1024L;
    private static final long INDEX_BUFFER_SIZE = 2L * 1024L * 1024L;

    private static final Ring VERTEX_RING = new Ring("BBS transient vertices", GpuBuffer.USAGE_VERTEX, VERTEX_BUFFER_SIZE);
    private static final Ring INDEX_RING = new Ring("BBS transient indices", GpuBuffer.USAGE_INDEX, INDEX_BUFFER_SIZE);

    /** Advances to the next in-flight frame slot at the start of each rendered frame. */
    public static void beginFrame()
    {
        VERTEX_RING.beginFrame();
        INDEX_RING.beginFrame();
    }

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
        private final List<List<GpuBuffer>> framePools = new ArrayList<>(FRAMES_IN_FLIGHT);
        private int frameSlot;
        private int poolIndex;
        private long cursor;

        private Ring(String label, int usage, long size)
        {
            this.label = label;
            this.usage = usage;
            this.size = size;

            for (int i = 0; i < FRAMES_IN_FLIGHT; i++)
            {
                this.framePools.add(new ArrayList<>(MAX_RETAINED_PER_FRAME));
            }
        }

        private void beginFrame()
        {
            this.frameSlot = (this.frameSlot + 1) % FRAMES_IN_FLIGHT;
            this.poolIndex = 0;
            this.cursor = 0L;

            List<GpuBuffer> pool = this.framePools.get(this.frameSlot);

            /* Release overflow buffers from unusually heavy frames once all in-flight uses have completed. */
            while (pool.size() > MAX_RETAINED_PER_FRAME)
            {
                GpuBuffer extra = pool.remove(pool.size() - 1);

                if (extra != null && !extra.isClosed())
                {
                    extra.close();
                }
            }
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
                this.poolIndex++;
                this.cursor = 0L;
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
            List<GpuBuffer> pool = this.framePools.get(this.frameSlot);

            while (pool.size() <= this.poolIndex)
            {
                pool.add(null);
            }

            GpuBuffer current = pool.get(this.poolIndex);

            if (current == null || current.isClosed())
            {
                int slot = this.frameSlot;
                int chunk = this.poolIndex;

                current = device.createBuffer(
                    () -> this.label + " #" + slot + "." + chunk,
                    this.usage | GpuBuffer.USAGE_MAP_WRITE | GpuBuffer.USAGE_HINT_CLIENT_STORAGE,
                    this.size
                );
                pool.set(this.poolIndex, current);
                this.cursor = 0L;
            }

            return current;
        }
    }
}

package mchorse.bbs_mod.client.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;

/**
 * Compatibility bridge for BBS geometry building.
 * Wraps {@link ByteBufferBuilder} and {@link BufferBuilder}.
 */
public class Tesselator
{
    private static final int MAX_MEMORY = 0x300000;
    private static final Tesselator INSTANCE = new Tesselator();

    private final ByteBufferBuilder buffer;

    public static Tesselator getInstance()
    {
        return INSTANCE;
    }

    public Tesselator(int capacity)
    {
        this.buffer = new ByteBufferBuilder(capacity);
    }

    public Tesselator()
    {
        this(MAX_MEMORY);
    }

    public BufferBuilder begin(PrimitiveTopology topology, VertexFormat format)
    {
        return new BufferBuilder(this.buffer, topology, format);
    }

    public void clear()
    {
        this.buffer.clear();
    }
}

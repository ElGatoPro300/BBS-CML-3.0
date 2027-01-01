package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.buffers.BufferUsage;
import com.mojang.blaze3d.vertex.VertexBuffer;

/** Meshes that are kept in the graphics card. */
public final class VertexBuffers
{
    private VertexBuffers()
    {}

    /** One that is written once. */
    public static VertexBuffer fixed()
    {
        return new VertexBuffer(BufferUsage.STATIC_WRITE);
    }

    /** One that is written again and again. */
    public static VertexBuffer changing()
    {
        return new VertexBuffer(BufferUsage.DYNAMIC_WRITE);
    }
}

package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.VertexBuffer;

/** Meshes that are kept in the graphics card. */
public final class VertexBuffers
{
    private VertexBuffers()
    {}

    /** One that is written once. */
    public static VertexBuffer fixed()
    {
        return new VertexBuffer(VertexBuffer.Usage.STATIC);
    }

    /** One that is written again and again. */
    public static VertexBuffer changing()
    {
        return new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
    }
}

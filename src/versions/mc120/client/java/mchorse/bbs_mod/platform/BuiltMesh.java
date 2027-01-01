package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;

/** The vertices of a builder that has ended, until they are drawn or closed. */
public final class BuiltMesh implements AutoCloseable
{
    private final BufferBuilder.RenderedBuffer data;
    private boolean closed;

    public BuiltMesh(BufferBuilder.RenderedBuffer data)
    {
        this.data = data;
    }

    public VertexFormat format()
    {
        return this.data.drawState().format();
    }

    public VertexFormat.Mode mode()
    {
        return this.data.drawState().mode();
    }

    public int vertexCount()
    {
        return this.data.drawState().vertexCount();
    }

    public ByteBuffer vertexBuffer()
    {
        return this.data.vertexBuffer();
    }

    /** @return what the game draws or uploads, which closes it */
    public BufferBuilder.RenderedBuffer take()
    {
        this.closed = true;

        return this.data;
    }

    @Override
    public void close()
    {
        if (!this.closed)
        {
            this.closed = true;
            this.data.release();
        }
    }

    /** How many indices its faces take. */
    public int indexCount()
    {
        return this.data.drawState().indexCount();
    }
}

package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;

import java.nio.ByteBuffer;

/** The vertices of a builder that has ended, until they are drawn or closed. */
public final class BuiltMesh implements AutoCloseable
{
    private final MeshData data;
    private boolean closed;

    public BuiltMesh(MeshData data)
    {
        this.data = data;
    }

    public VertexFormat format()
    {
        return this.data.drawState().format();
    }

    public VertexFormat.Mode mode()
    {
        return this.data.drawState().primitiveTopology();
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
    public MeshData take()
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
            this.data.close();
        }
    }

    /** How many indices its faces take. */
    public int indexCount()
    {
        return this.data.drawState().indexCount();
    }
}

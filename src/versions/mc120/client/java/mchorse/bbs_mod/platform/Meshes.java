package mchorse.bbs_mod.platform;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Starts, ends and draws the shared builder of the game. */
public final class Meshes
{
    private Meshes()
    {}

    public static BufferBuilder begin(VertexFormat.Mode mode, VertexFormat format)
    {
        BufferBuilder builder = Tesselator.getInstance().getBuilder();

        builder.begin(mode, format);

        return builder;
    }

    /** @return {@code null} when nothing was written */
    public static BuiltMesh build(BufferBuilder builder)
    {
        BufferBuilder.RenderedBuffer data = builder.endOrDiscardIfEmpty();

        return data == null ? null : new BuiltMesh(data);
    }

    /** Ends the builder and draws it with the current shader. */
    public static void draw(BufferBuilder builder)
    {
        BufferUploader.drawWithShader(builder.end());
    }

    /** Draws the mesh with the current shader, and closes it. */
    public static void draw(BuiltMesh mesh)
    {
        BufferUploader.drawWithShader(mesh.take());
    }

    /** Ends the builder and leaves it in the buffer, that has to be bound. */
    public static void upload(VertexBuffer buffer, BufferBuilder builder)
    {
        buffer.upload(builder.end());
    }

    /** Leaves the mesh in the buffer, that has to be bound, and closes it. */
    public static void upload(VertexBuffer buffer, BuiltMesh mesh)
    {
        buffer.upload(mesh.take());
    }
}

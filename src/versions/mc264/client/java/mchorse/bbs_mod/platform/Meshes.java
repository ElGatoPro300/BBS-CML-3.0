package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.rendering.holes.PlacedFormats;
import mchorse.bbs_mod.client.rendering.holes.PlacedLayer;
import mchorse.bbs_mod.graphics.ImmediateDraw;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

/** Meshes that are written and drawn at once, with the program of {@link Programs#use} and the state there is. */
public final class Meshes
{
    private Meshes()
    {}

    public static BufferBuilder begin(VertexFormat.Mode mode, VertexFormat format)
    {
        return Tesselator.getInstance().begin(mode, format);
    }

    /** @return {@code null} when nothing was written */
    public static BuiltMesh build(BufferBuilder builder)
    {
        MeshData data = builder.build();

        return data == null ? null : new BuiltMesh(data, builder.format);
    }

    public static void draw(BufferBuilder builder)
    {
        draw(builder.buildOrThrow(), builder.format);
    }

    public static void draw(BuiltMesh mesh)
    {
        draw(mesh.take(), mesh.format());
    }

    private static void draw(MeshData data, VertexFormat format)
    {
        RenderPipeline pipeline = BBSShaders.pipelineOf(Programs.current());

        /* Vertices with room for the holes of a dissolve need the pipeline that reads them */
        ImmediateDraw.draw(data, PlacedFormats.isPlaced(format) ? PlacedLayer.withRoom(pipeline) : pipeline, true);
    }
}

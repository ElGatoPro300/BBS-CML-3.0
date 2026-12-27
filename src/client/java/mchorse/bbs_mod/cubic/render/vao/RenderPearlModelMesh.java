package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.TransientBufferRing;
import mchorse.bbs_mod.utils.iris.IrisCustomPass;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.List;

/**
 * Packs triangle mesh arrays from {@link ModelVAO} and {@link BOBJModelVAO} into a
 * RenderPearl {@link MeshData} and draws them through {@link RenderPearlDraw} on
 * non-OpenGL backends (Vulkan).
 */
public final class RenderPearlModelMesh
{
    /** The attribute of the extended formats of Iris, two floats. */
    private static final String MID_TEXTURE = "mc_midTexCoord";

    private RenderPearlModelMesh()
    {}

    public static void drawTriangles(
        float[] vertices,
        float[] normals,
        float[] texCoords,
        byte[] perVertexRgba,
        float[] perVertexAlpha,
        VertexFormat requestedFormat,
        RenderPipeline requestedPipeline,
        Matrix4f modelView,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        int first,
        int count
    )
    {
        drawTriangles(vertices, normals, texCoords, perVertexRgba, perVertexAlpha, null,
            requestedFormat, requestedPipeline, modelView, r, g, b, a, light, overlay, first, count);
    }

    /**
     * Same as the other overload, but a non-null {@code perVertexLight} (two ints per vertex)
     * replaces the constant light as UV2 of each vertex: bone picking reads the bone index there.
     */
    public static void drawTriangles(
        float[] vertices,
        float[] normals,
        float[] texCoords,
        byte[] perVertexRgba,
        float[] perVertexAlpha,
        int[] perVertexLight,
        VertexFormat requestedFormat,
        RenderPipeline requestedPipeline,
        Matrix4f modelView,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        int first,
        int count
    )
    {
        drawTriangles(new MeshArrays(vertices, normals, texCoords, perVertexRgba, perVertexAlpha, perVertexLight), null, 0,
            requestedFormat, requestedPipeline, modelView, r, g, b, a, light, overlay, first, count, null);
    }

    /**
     * Draws through a mesh kept on the GPU: the vertices are packed again only when what goes into them changed (the
     * arrays, {@code version}, the format, the color, the light or the overlay); a null {@code retained} packs every draw.
     *
     * @param version what the owner bumps whenever it writes into one of the arrays in place
     * @param order   the vertices to draw of a retained mesh, three for each triangle, or {@code null} for the run as it comes
     */
    public static void drawTriangles(
        MeshArrays arrays,
        RetainedModelMesh retained,
        int version,
        VertexFormat requestedFormat,
        RenderPipeline requestedPipeline,
        Matrix4f modelView,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        int first,
        int count,
        int[] order
    )
    {
        float[] vertices = arrays.vertices();

        if (vertices == null || count <= 0)
        {
            return;
        }

        int maxVertices = vertices.length / 3;

        if (first < 0 || first >= maxVertices)
        {
            return;
        }

        int drawCount = Math.min(count, maxVertices - first);

        if (drawCount <= 0)
        {
            return;
        }

        RenderPipeline basePipeline = requestedPipeline != null ? requestedPipeline : ShaderDrawScope.getCurrentPipeline();

        if (basePipeline == null)
        {
            basePipeline = BBSShaders.modelPipeline;
        }

        basePipeline = BBSRendering.resolveImmediatePipeline(basePipeline);

        RenderPipeline pipeline = PipelineVariants.asTriangles(basePipeline);
        boolean useIris = BBSRendering.isIrisLoaded()
            && !BBSRendering.isRenderingIsolatedContent()
            && RenderPearlDraw.isMainTarget()
            && IrisUtils.hasShaderOverride(pipeline);

        VertexFormat format = formatOf(pipeline, requestedFormat);
        Runnable draw = retained != null
            ? () -> retained.draw(arrays, version, format, pipeline, modelView, r, g, b, a, light, overlay, first, drawCount, order)
            : () -> packAndDraw(arrays, format, pipeline, modelView, r, g, b, a, light, overlay, first, drawCount);

        if (!useIris && BBSRendering.isIrisLoaded())
        {
            IrisCustomPass.run(() ->
            {
                draw.run();

                return null;
            });

            return;
        }

        draw.run();
    }

    /** The format the pipeline reads: the one of its first vertex buffer, else the one asked for, else the entity one. */
    private static VertexFormat formatOf(RenderPipeline pipeline, VertexFormat requestedFormat)
    {
        VertexFormat format = pipeline.getVertexFormatBinding(0);

        if (format != null)
        {
            return format;
        }

        return requestedFormat != null ? requestedFormat : DefaultVertexFormat.ENTITY;
    }

    private static void packAndDraw(MeshArrays arrays, VertexFormat format, RenderPipeline pipeline, Matrix4f modelView,
        float r, float g, float b, float a, int light, int overlay, int first, int drawCount)
    {
        GpuDevice device = RenderSystem.tryGetDevice();

        if (device != null && ModelVertexPacker.supports(format))
        {
            GpuBufferSlice slice = TransientBufferRing.uploadVertices(device, ModelVertexPacker.pack(arrays, format, r, g, b, a, light, overlay, first, drawCount));

            if (slice != null)
            {
                RenderPearlDraw.drawVertices(slice, 0, drawCount, pipeline, modelView, null, true);

                return;
            }
        }

        try (ByteBufferBuilder byteBuffer = ByteBufferBuilder.exactlySized(Math.max(1, drawCount * format.getVertexSize())))
        {
            MeshData mesh = pack(byteBuffer, arrays, format, r, g, b, a, light, overlay, first, drawCount);

            if (mesh != null)
            {
                RenderPearlDraw.draw(mesh, pipeline, List.of(), modelView, null, true);
            }
        }
    }

    /**
     * Packs a run of vertices in the given format into the builder (which keeps the memory: the mesh is only valid
     * while it is open).
     */
    static MeshData pack(ByteBufferBuilder byteBuffer, MeshArrays arrays, VertexFormat format,
        float r, float g, float b, float a, int light, int overlay, int first, int drawCount)
    {
        float[] vertices = arrays.vertices();
        float[] normals = arrays.normals();
        float[] texCoords = arrays.texCoords();
        byte[] perVertexRgba = arrays.rgba();
        float[] perVertexAlpha = arrays.alpha();
        int[] perVertexLight = arrays.light();
        boolean posTexOnly = format == DefaultVertexFormat.POSITION_TEX;
        boolean posTexColor = format == DefaultVertexFormat.POSITION_TEX_COLOR;
        boolean posTexLightColor = format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
        int overlayU = overlay & 0xFFFF;
        int overlayV = (overlay >> 16) & 0xFFFF;
        int lightU = light & 0xFFFF;
        int lightV = (light >> 16) & 0xFFFF;
        int baseR = toColorByte(r);
        int baseG = toColorByte(g);
        int baseB = toColorByte(b);
        int baseA = toColorByte(a);

        BufferBuilder builder = new BufferBuilder(byteBuffer, PrimitiveTopology.TRIANGLES, format);

        for (int tIdx = 0; tIdx < drawCount; tIdx++)
        {
            int i = first + tIdx;
            int p = i * 3;
            int t = i * 2;
            float x = vertices[p];
            float y = vertices[p + 1];
            float z = vertices[p + 2];
            float u = texCoords != null && t + 1 < texCoords.length ? texCoords[t] : 0F;
            float v = texCoords != null && t + 1 < texCoords.length ? texCoords[t + 1] : 0F;

            if (posTexOnly)
            {
                builder.addVertex(x, y, z).setUv(u, v);
                continue;
            }

            int vr = baseR;
            int vg = baseG;
            int vb = baseB;
            int va = baseA;

            if (perVertexRgba != null && i * 4 + 3 < perVertexRgba.length)
            {
                vr = perVertexRgba[i * 4] & 0xFF;
                vg = perVertexRgba[i * 4 + 1] & 0xFF;
                vb = perVertexRgba[i * 4 + 2] & 0xFF;
                va = perVertexRgba[i * 4 + 3] & 0xFF;
            }
            else if (perVertexAlpha != null && i < perVertexAlpha.length)
            {
                va = toColorByte(a * perVertexAlpha[i]);
            }

            int vLightU = lightU;
            int vLightV = lightV;

            if (perVertexLight != null && i * 2 + 1 < perVertexLight.length)
            {
                vLightU = perVertexLight[i * 2];
                vLightV = perVertexLight[i * 2 + 1];
            }

            if (posTexColor)
            {
                builder.addVertex(x, y, z).setUv(u, v).setColor(vr, vg, vb, va);
            }
            else if (posTexLightColor)
            {
                builder.addVertex(x, y, z).setUv(u, v).setUv2(vLightU, vLightV).setColor(vr, vg, vb, va);
            }
            else
            {
                float nx = normals != null && p + 2 < normals.length ? normals[p] : 0F;
                float ny = normals != null && p + 2 < normals.length ? normals[p + 1] : 1F;
                float nz = normals != null && p + 2 < normals.length ? normals[p + 2] : 0F;

                builder.addVertex(x, y, z)
                    .setColor(vr, vg, vb, va)
                    .setUv(u, v)
                    .setUv1(overlayU, overlayV)
                    .setUv2(vLightU, vLightV)
                    .setNormal(nx, ny, nz);
            }
        }

        MeshData mesh = builder.build();

        if (mesh != null && arrays.midTexCoords() != null)
        {
            putMidTexCoords(mesh.vertexBuffer(), arrays.midTexCoords(), format, first, drawCount);
        }

        return mesh;
    }

    /**
     * Writes the middle of the texture of each face over the one Iris filled, which is the one of each triangle: a face
     * that was cut to be bent has many, and a pack would take each of them for a face of its own.
     */
    private static void putMidTexCoords(ByteBuffer vertices, float[] midTexCoords, VertexFormat format, int first, int count)
    {
        VertexFormatElement element = format.getElement(MID_TEXTURE);

        if (element == null || (first + count) * 2 > midTexCoords.length)
        {
            return;
        }

        long address = MemoryUtil.memAddress(vertices) + element.offset();

        for (int i = 0; i < count; i++)
        {
            long vertex = address + (long) i * format.getVertexSize();

            MemoryUtil.memPutFloat(vertex, midTexCoords[(first + i) * 2]);
            MemoryUtil.memPutFloat(vertex + 4, midTexCoords[(first + i) * 2 + 1]);
        }
    }

    static int toColorByte(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }

    /**
     * The arrays a mesh is packed from: three floats a vertex for the positions and the normals, two for the texture,
     * and the optional per-vertex color (four bytes), alpha, light (two ints) and middle of the texture of its face
     * (two floats, only for the extended formats of Iris).
     */
    public record MeshArrays(float[] vertices, float[] normals, float[] texCoords, byte[] rgba, float[] alpha, int[] light, float[] midTexCoords)
    {
        public MeshArrays(float[] vertices, float[] normals, float[] texCoords, byte[] rgba, float[] alpha, int[] light)
        {
            this(vertices, normals, texCoords, rgba, alpha, light, null);
        }
    }
}

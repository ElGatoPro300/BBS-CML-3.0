package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.graphics.RenderPearlDraw;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.utils.iris.IrisCustomPass;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

import java.util.List;

/**
 * Packs triangle mesh arrays from {@link ModelVAO} and {@link BOBJModelVAO} into a
 * RenderPearl {@link MeshData} and draws them through {@link RenderPearlDraw} on
 * non-OpenGL backends (Vulkan).
 */
public final class RenderPearlModelMesh
{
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

        if (!useIris && BBSRendering.isIrisLoaded())
        {
            IrisCustomPass.run(() ->
            {
                packAndDraw(vertices, normals, texCoords, perVertexRgba, perVertexAlpha, perVertexLight,
                    requestedFormat, pipeline, modelView, r, g, b, a, light, overlay, first, drawCount);

                return null;
            });

            return;
        }

        packAndDraw(vertices, normals, texCoords, perVertexRgba, perVertexAlpha, perVertexLight,
            requestedFormat, pipeline, modelView, r, g, b, a, light, overlay, first, drawCount);
    }

    private static void packAndDraw(
        float[] vertices,
        float[] normals,
        float[] texCoords,
        byte[] perVertexRgba,
        float[] perVertexAlpha,
        int[] perVertexLight,
        VertexFormat requestedFormat,
        RenderPipeline pipeline,
        Matrix4f modelView,
        float r,
        float g,
        float b,
        float a,
        int light,
        int overlay,
        int first,
        int drawCount
    )
    {
        VertexFormat format = pipeline.getVertexFormatBinding(0);

        if (format == null)
        {
            format = requestedFormat != null ? requestedFormat : DefaultVertexFormat.ENTITY;
        }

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

        try (ByteBufferBuilder byteBuffer = ByteBufferBuilder.exactlySized(Math.max(1, drawCount * format.getVertexSize())))
        {
            BufferBuilder builder = new BufferBuilder(byteBuffer, PrimitiveTopology.TRIANGLES, format);

            boolean reverseWinding = GlState.isFrontFaceCulled() && (drawCount % 3 == 0);

            for (int tIdx = 0; tIdx < drawCount; tIdx++)
            {
                int i = first + (reverseWinding ? swapTriangleIndex(tIdx) : tIdx);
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

            if (mesh != null)
            {
                RenderPearlDraw.draw(mesh, pipeline, List.of(), modelView, null, true);
            }
        }
    }

    private static int swapTriangleIndex(int index)
    {
        int mod = index % 3;

        if (mod == 1)
        {
            return index + 1;
        }

        if (mod == 2)
        {
            return index - 1;
        }

        return index;
    }

    private static int toColorByte(float value)
    {
        return Math.round(Math.max(0F, Math.min(1F, value)) * 255F);
    }
}

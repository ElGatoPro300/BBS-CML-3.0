package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.forms.forms.utils.CurvedPlaneGeometry;
import mchorse.bbs_mod.utils.colors.Color;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.vertex.VertexFormat;

/**
 * Tessellates a double-sided cylindrical strip from {@link CurvedPlaneGeometry}
 * for curved {@link mchorse.bbs_mod.forms.forms.BillboardForm} and
 * {@link mchorse.bbs_mod.forms.forms.VideoForm} surfaces.
 */
public final class CurvedQuadBuilder
{
    public static MeshData build(
        VertexFormat format,
        PoseStack matrices,
        PoseStack.Pose normalEntry,
        Color color,
        float[] quadXY,
        float[] uvXY,
        CurvedPlaneGeometry.CurveConfig curve,
        int overlay,
        int light,
        float frontNz,
        boolean formUv
    )
    {
        CurvedPlaneGeometry.Vertex[] strip = CurvedPlaneGeometry.buildStrip(quadXY, uvXY, curve, frontNz);
        int segments = curve.clampedSegments();
        boolean vertical = curve.isVertical();
        Matrix4f matrix = matrices.last().pose();
        PoseStack.Pose entry = normalEntry != null ? normalEntry : matrices.last();
        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, format);

        /* Front faces */
        for (int i = 0; i < segments; i++)
        {
            CurvedPlaneGeometry.Vertex a0 = strip[i * 2];
            CurvedPlaneGeometry.Vertex b0 = strip[i * 2 + 1];
            CurvedPlaneGeometry.Vertex a1 = strip[(i + 1) * 2];
            CurvedPlaneGeometry.Vertex b1 = strip[(i + 1) * 2 + 1];

            if (!vertical)
            {
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, 1F, b0, a1, a0);
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, 1F, b0, b1, a1);
            }
            else
            {
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, 1F, a0, b1, a1);
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, 1F, a0, b0, b1);
            }
        }

        /* Back faces */
        for (int i = 0; i < segments; i++)
        {
            CurvedPlaneGeometry.Vertex a0 = strip[i * 2];
            CurvedPlaneGeometry.Vertex b0 = strip[i * 2 + 1];
            CurvedPlaneGeometry.Vertex a1 = strip[(i + 1) * 2];
            CurvedPlaneGeometry.Vertex b1 = strip[(i + 1) * 2 + 1];

            if (!vertical)
            {
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, -1F, a0, a1, b0);
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, -1F, a1, b1, b0);
            }
            else
            {
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, -1F, a1, b1, a0);
                emitTri(format, builder, matrix, entry, color, overlay, light, formUv, -1F, b1, b0, a0);
            }
        }

        return builder.buildOrThrow();
    }

    private static void emitTri(
        VertexFormat format,
        VertexConsumer consumer,
        Matrix4f matrix,
        PoseStack.Pose entry,
        Color color,
        int overlay,
        int light,
        boolean formUv,
        float normalSign,
        CurvedPlaneGeometry.Vertex v1,
        CurvedPlaneGeometry.Vertex v2,
        CurvedPlaneGeometry.Vertex v3
    )
    {
        emitVertex(format, consumer, matrix, entry, color, overlay, light, formUv, normalSign, v1);
        emitVertex(format, consumer, matrix, entry, color, overlay, light, formUv, normalSign, v2);
        emitVertex(format, consumer, matrix, entry, color, overlay, light, formUv, normalSign, v3);
    }

    private static void emitVertex(
        VertexFormat format,
        VertexConsumer consumer,
        Matrix4f matrix,
        PoseStack.Pose entry,
        Color color,
        int overlay,
        int light,
        boolean formUv,
        float normalSign,
        CurvedPlaneGeometry.Vertex v
    )
    {
        float u = formUv ? v.x() * 2F : v.u();
        float vv = formUv ? v.y() * 2F : v.v();

        if (format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR)
        {
            consumer.addVertex(matrix, v.x(), v.y(), v.z()).setUv(u, vv).setLight(light).setColor(color.r, color.g, color.b, color.a);

            return;
        }

        if (format == DefaultVertexFormat.POSITION_TEX_COLOR)
        {
            consumer.addVertex(matrix, v.x(), v.y(), v.z()).setUv(u, vv).setColor(color.r, color.g, color.b, color.a);

            return;
        }

        consumer.addVertex(matrix, v.x(), v.y(), v.z())
            .setColor(color.r, color.g, color.b, color.a)
            .setUv(u, vv)
            .setOverlay(overlay)
            .setLight(light)
            .setNormal(entry, v.nx() * normalSign, v.ny() * normalSign, v.nz() * normalSign);
    }

    private CurvedQuadBuilder()
    {}
}

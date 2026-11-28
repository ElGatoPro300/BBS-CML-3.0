package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.forms.forms.utils.CurvedPlaneGeometry;
import mchorse.bbs_mod.utils.colors.Color;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferBuilder.BuiltBuffer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix4f;

/**
 * Tessellates a double-sided cylindrical strip from {@link CurvedPlaneGeometry}
 * for curved {@link mchorse.bbs_mod.forms.forms.BillboardForm} and
 * {@link mchorse.bbs_mod.forms.forms.VideoForm} surfaces.
 */
public final class CurvedQuadBuilder
{
    public static BuiltBuffer build(
        VertexFormat format,
        MatrixStack matrices,
        MatrixStack.Entry normalEntry,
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
        Matrix4f matrix = matrices.peek().getPositionMatrix();
        MatrixStack.Entry entry = normalEntry != null ? normalEntry : matrices.peek();
        BufferBuilder builder = Tessellator.getInstance().getBuffer();

        builder.begin(VertexFormat.DrawMode.TRIANGLES, format);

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

        return builder.end();
    }

    private static void emitTri(
        VertexFormat format,
        VertexConsumer consumer,
        Matrix4f matrix,
        MatrixStack.Entry entry,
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
        MatrixStack.Entry entry,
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

        if (format == VertexFormats.POSITION_TEXTURE_LIGHT_COLOR)
        {
            consumer.vertex(matrix, v.x(), v.y(), v.z()).texture(u, vv).light(light).color(color.r, color.g, color.b, color.a).next();

            return;
        }

        if (format == VertexFormats.POSITION_TEXTURE_COLOR)
        {
            consumer.vertex(matrix, v.x(), v.y(), v.z()).texture(u, vv).color(color.r, color.g, color.b, color.a).next();

            return;
        }

        consumer.vertex(matrix, v.x(), v.y(), v.z())
            .color(color.r, color.g, color.b, color.a)
            .texture(u, vv)
            .overlay(overlay)
            .light(light)
            .normal(entry.getNormalMatrix(), v.nx() * normalSign, v.ny() * normalSign, v.nz() * normalSign).next();
    }

    private CurvedQuadBuilder()
    {}
}

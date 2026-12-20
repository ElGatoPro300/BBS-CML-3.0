package mchorse.bbs_mod.cubic.render.vao;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * Packs the vertices of a model straight into memory, the bytes {@code BufferBuilder} would write for the same
 * vertices without its call per attribute. Only the vanilla formats the models are drawn with: the extended formats
 * of Iris go through {@code BufferBuilder}, which Iris hooks to fill the tangents and the middle of the texture.
 */
final class ModelVertexPacker
{
    private static final ThreadLocal<ByteBuffer> SCRATCH = new ThreadLocal<>();

    private ModelVertexPacker()
    {}

    static boolean supports(VertexFormat format)
    {
        return format == DefaultVertexFormat.ENTITY
            || format == DefaultVertexFormat.POSITION_TEX
            || format == DefaultVertexFormat.POSITION_TEX_COLOR
            || format == DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR;
    }

    /**
     * Packs a run of vertices into a scratch buffer of the thread, which is reused by the next call: what is returned
     * is only valid until then, so it has to be uploaded right away.
     */
    static ByteBuffer pack(RenderPearlModelMesh.MeshArrays arrays, VertexFormat format,
        float r, float g, float b, float a, int light, int overlay, int first, int count)
    {
        int stride = format.getVertexSize();
        ByteBuffer out = scratch(count * stride);
        long address = MemoryUtil.memAddress(out);
        int position = offset(format, "Position");
        int color = offset(format, "Color");
        int uv0 = offset(format, "UV0");
        int uv1 = offset(format, "UV1");
        int uv2 = offset(format, "UV2");
        int normal = offset(format, "Normal");
        float[] vertices = arrays.vertices();
        float[] normals = arrays.normals();
        float[] texCoords = arrays.texCoords();
        byte[] rgba = arrays.rgba();
        float[] alpha = arrays.alpha();
        int[] lights = arrays.light();
        int baseColor = packColor(RenderPearlModelMesh.toColorByte(r), RenderPearlModelMesh.toColorByte(g), RenderPearlModelMesh.toColorByte(b), RenderPearlModelMesh.toColorByte(a));
        int overlayPacked = (overlay & 0xFFFF) | (overlay >> 16 & 0xFFFF) << 16;
        int lightPacked = (light & 0xFFFF) | (light >> 16 & 0xFFFF) << 16;

        for (int v = 0; v < count; v++)
        {
            int i = first + v;
            int p = i * 3;
            int t = i * 2;
            long vertex = address + (long) v * stride;

            MemoryUtil.memPutFloat(vertex + position, vertices[p]);
            MemoryUtil.memPutFloat(vertex + position + 4, vertices[p + 1]);
            MemoryUtil.memPutFloat(vertex + position + 8, vertices[p + 2]);

            if (uv0 >= 0)
            {
                boolean hasUv = texCoords != null && t + 1 < texCoords.length;

                MemoryUtil.memPutFloat(vertex + uv0, hasUv ? texCoords[t] : 0F);
                MemoryUtil.memPutFloat(vertex + uv0 + 4, hasUv ? texCoords[t + 1] : 0F);
            }

            if (color >= 0)
            {
                int packed = baseColor;

                if (rgba != null && i * 4 + 3 < rgba.length)
                {
                    packed = packColor(rgba[i * 4] & 0xFF, rgba[i * 4 + 1] & 0xFF, rgba[i * 4 + 2] & 0xFF, rgba[i * 4 + 3] & 0xFF);
                }
                else if (alpha != null && i < alpha.length)
                {
                    packed = (baseColor & 0x00FFFFFF) | RenderPearlModelMesh.toColorByte(a * alpha[i]) << 24;
                }

                MemoryUtil.memPutInt(vertex + color, packed);
            }

            if (uv1 >= 0)
            {
                MemoryUtil.memPutInt(vertex + uv1, overlayPacked);
            }

            if (uv2 >= 0)
            {
                int vertexLight = lightPacked;

                if (lights != null && i * 2 + 1 < lights.length)
                {
                    vertexLight = (lights[i * 2] & 0xFFFF) | (lights[i * 2 + 1] & 0xFFFF) << 16;
                }

                MemoryUtil.memPutInt(vertex + uv2, vertexLight);
            }

            if (normal >= 0)
            {
                boolean hasNormal = normals != null && p + 2 < normals.length;

                MemoryUtil.memPutByte(vertex + normal, normalByte(hasNormal ? normals[p] : 0F));
                MemoryUtil.memPutByte(vertex + normal + 1, normalByte(hasNormal ? normals[p + 1] : 1F));
                MemoryUtil.memPutByte(vertex + normal + 2, normalByte(hasNormal ? normals[p + 2] : 0F));
            }
        }

        out.limit(count * stride);

        return out;
    }

    /** The bytes red, green, blue, alpha in memory order (a little-endian int). */
    private static int packColor(int r, int g, int b, int a)
    {
        return r | g << 8 | b << 16 | a << 24;
    }

    /** A normal component as a signed byte, as the normal of {@code BufferBuilder}. */
    private static byte normalByte(float value)
    {
        return (byte) ((int) (Math.max(-1F, Math.min(1F, value)) * 127F) & 0xFF);
    }

    private static int offset(VertexFormat format, String name)
    {
        VertexFormatElement element = format.getElement(name);

        return element == null ? -1 : element.offset();
    }

    private static ByteBuffer scratch(int bytes)
    {
        ByteBuffer buffer = SCRATCH.get();

        if (buffer == null || buffer.capacity() < bytes)
        {
            if (buffer != null)
            {
                MemoryUtil.memFree(buffer);
            }

            /* Grown by half again, so a model that grows a little does not allocate every draw */
            buffer = MemoryUtil.memAlloc(Math.max(bytes, bytes + bytes / 2));
            SCRATCH.set(buffer);
        }

        buffer.clear();

        return buffer;
    }
}

package mchorse.bbs_mod.forms.structure;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

import java.nio.ByteBuffer;

/** Writes the vertices of a baked layer where the structure is drawn, with its light and its tint. */
final class BakedVertices
{
    private BakedVertices()
    {}

    /** @param spots where each vertex is on the picture of its holes ({@link mchorse.bbs_mod.client.rendering.holes.Holes}), which goes in the place of the overlay, or {@code null} for none */
    static void write(
        VertexConsumer out, ByteBuffer buf, Matrix4f pose, Matrix3f normalMatrix, int contextBlock, int contextSky, int tint, boolean picking, boolean skyOccluded, int[] spots, int first, int count
    )
    {
        Vector4f position = new Vector4f();
        Vector3f normal = new Vector3f();

        int tintA = tint >>> 24;
        int tintR = (tint >> 16) & 0xFF;
        int tintG = (tint >> 8) & 0xFF;
        int tintB = tint & 0xFF;

        for (int i = first; i < first + count; i++)
        {
            int base = i * BakedBuffer.STRIDE;

            position.set(buf.getFloat(base), buf.getFloat(base + 4), buf.getFloat(base + 8), 1F);
            pose.transform(position);

            int r = (buf.get(base + 12) & 0xFF) * tintR / 255;
            int g = (buf.get(base + 13) & 0xFF) * tintG / 255;
            int b = (buf.get(base + 14) & 0xFF) * tintB / 255;
            int a = (buf.get(base + 15) & 0xFF) * tintA / 255;

            float u = buf.getFloat(base + 16);
            float v = buf.getFloat(base + 20);

            int bakedLight = buf.getInt(base + 24);
            int bakedBlock = bakedLight & 0xFFFF;
            int bakedSky = (bakedLight >>> 16) & 0xFFFF;

            normal.set(buf.get(base + 28) / 127F, buf.get(base + 29) / 127F, buf.get(base + 30) / 127F);
            normalMatrix.transform(normal);

            int lightU = picking ? 0 : Math.max(bakedBlock, contextBlock);
            int lightV = picking ? 0 : (skyOccluded ? Math.min(bakedSky, contextSky) : contextSky);

            emitVertex(out, position.x, position.y, position.z, r, g, b, a, u, v,
                spots == null ? OverlayTexture.NO_OVERLAY : spots[i], lightU, lightV, normal.x, normal.y, normal.z);
        }
    }

    private static void emitVertex(VertexConsumer out, float x, float y, float z, int r, int g, int b, int a,
        float u, float v, int overlay, int blockLight, int skyLight, float nx, float ny, float nz)
    {
        out.vertex(x, y, z)
            .color(r, g, b, a)
            .uv(u, v)
            .overlayCoords(overlay)
            .uv2(blockLight, skyLight)
            .normal(nx, ny, nz)
            .endVertex();
    }
}

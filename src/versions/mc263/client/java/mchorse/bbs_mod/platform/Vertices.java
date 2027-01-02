package mchorse.bbs_mod.platform;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Writes vertices with the names of this version of the game. The methods that say several things of a vertex write it whole, in that order, which is the one of its format;
 * who writes one piece by piece calls {@link #end} after the last of them.
 */
public final class Vertices
{
    /** Whether the pieces of a vertex have to come in the order of its format. */
    public static final boolean ORDERED = false;

    private Vertices()
    {}

    public static VertexConsumer position(VertexConsumer consumer, float x, float y, float z)
    {
        return consumer.addVertex(x, y, z);
    }

    public static VertexConsumer position(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z)
    {
        return consumer.addVertex(matrix, x, y, z);
    }

    public static void color(VertexConsumer consumer, int color)
    {
        consumer.setColor(color);
    }

    public static void color(VertexConsumer consumer, float red, float green, float blue, float alpha)
    {
        consumer.setColor(red, green, blue, alpha);
    }

    public static void color(VertexConsumer consumer, int red, int green, int blue, int alpha)
    {
        consumer.setColor(red, green, blue, alpha);
    }

    public static void texture(VertexConsumer consumer, float u, float v)
    {
        consumer.setUv(u, v);
    }

    /** See {@link VertexSink#onGlintTexture}. */
    public static void glintTexture(VertexConsumer consumer, float u, float v)
    {
        consumer.setUv3(u, v);
    }

    public static void overlay(VertexConsumer consumer, int overlay)
    {
        consumer.setOverlay(overlay);
    }

    public static void overlay(VertexConsumer consumer, int u, int v)
    {
        consumer.setUv1(u, v);
    }

    public static void light(VertexConsumer consumer, int light)
    {
        consumer.setLight(light);
    }

    public static void light(VertexConsumer consumer, int u, int v)
    {
        consumer.setUv2(u, v);
    }

    public static void normal(VertexConsumer consumer, float x, float y, float z)
    {
        consumer.setNormal(x, y, z);
    }

    public static void normal(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z)
    {
        consumer.setNormal(pose, x, y, z);
    }

    /** The vertex is whole: here the next one says it, or the end of the buffer. */
    public static void end(VertexConsumer consumer)
    {}

    /** The whole vertex of an entity in one call, which some writers do faster. */
    public static void entity(VertexConsumer consumer, float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z, color, u, v, overlay, light, normalX, normalY, normalZ);
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color)
    {
        consumer.addVertex(matrix, x, y, z).setColor(color);
    }

    public static void positionColor(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha)
    {
        consumer.addVertex(x, y, z).setColor(red, green, blue, alpha);
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha);
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha);
    }

    public static void positionColorLight(VertexConsumer consumer, float x, float y, float z, int color, int light)
    {
        consumer.addVertex(x, y, z).setColor(color).setLight(light);
    }

    public static void positionColorLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, int light)
    {
        consumer.addVertex(matrix, x, y, z).setColor(color).setLight(light);
    }

    public static void positionColorNormal(VertexConsumer consumer, float x, float y, float z, int color, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z).setColor(color).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, float u, float v, int light)
    {
        consumer.addVertex(matrix, x, y, z).setColor(color).setUv(u, v).setLight(light);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setUv2(blockLight, skyLight).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setUv2(blockLight, skyLight).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setUv2(blockLight, skyLight).setNormal(normalX, normalY, normalZ);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(matrix, x, y, z).setColor(red, green, blue, alpha).setUv(u, v).setOverlay(overlay).setUv2(blockLight, skyLight).setNormal(normalX, normalY, normalZ);
    }

    public static void positionTexture(VertexConsumer consumer, float x, float y, float z, float u, float v)
    {
        consumer.addVertex(x, y, z).setUv(u, v);
    }

    public static void positionTexture(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v);
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, int color)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v).setColor(color);
    }

    public static void positionTextureColor(VertexConsumer consumer, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha)
    {
        consumer.addVertex(x, y, z).setUv(u, v).setColor(red, green, blue, alpha);
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v).setColor(red, green, blue, alpha);
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, int red, int green, int blue, int alpha)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v).setColor(red, green, blue, alpha);
    }

    public static void positionTextureColorLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha, int light)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v).setColor(red, green, blue, alpha).setLight(light);
    }

    public static void positionTextureColorNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha, float normalX, float normalY, float normalZ)
    {
        consumer.addVertex(matrix, x, y, z).setUv(u, v).setColor(red, green, blue, alpha).setNormal(normalX, normalY, normalZ);
    }

    public static void positionTextureOverlay(VertexConsumer consumer, float x, float y, float z, float u, float v, int overlay)
    {
        consumer.addVertex(x, y, z).setUv(u, v).setOverlay(overlay);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, PoseStack.Pose pose, float normalX, float normalY, float normalZ)
    {
        position(consumer, matrix, x, y, z);
        color(consumer, red, green, blue, alpha);
        texture(consumer, u, v);
        overlay(consumer, overlay);
        light(consumer, light);
        normal(consumer, pose, normalX, normalY, normalZ);
        end(consumer);
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int light, PoseStack.Pose pose, float normalX, float normalY, float normalZ)
    {
        position(consumer, x, y, z);
        color(consumer, red, green, blue, alpha);
        texture(consumer, u, v);
        overlay(consumer, overlay);
        light(consumer, light);
        normal(consumer, pose, normalX, normalY, normalZ);
        end(consumer);
    }
}

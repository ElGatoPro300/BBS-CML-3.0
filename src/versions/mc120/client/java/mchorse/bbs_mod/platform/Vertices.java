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
    public static final boolean ORDERED = true;

    private Vertices()
    {}

    public static VertexConsumer position(VertexConsumer consumer, float x, float y, float z)
    {
        return consumer.vertex(x, y, z);
    }

    public static VertexConsumer position(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z)
    {
        return consumer.vertex(matrix, x, y, z);
    }

    public static void color(VertexConsumer consumer, int color)
    {
        consumer.color(color);
    }

    public static void color(VertexConsumer consumer, float red, float green, float blue, float alpha)
    {
        consumer.color(red, green, blue, alpha);
    }

    public static void color(VertexConsumer consumer, int red, int green, int blue, int alpha)
    {
        consumer.color(red, green, blue, alpha);
    }

    public static void texture(VertexConsumer consumer, float u, float v)
    {
        consumer.uv(u, v);
    }

    /** See {@link VertexSink#onGlintTexture}. */
    public static void glintTexture(VertexConsumer consumer, float u, float v)
    {}

    public static void overlay(VertexConsumer consumer, int overlay)
    {
        consumer.overlayCoords(overlay);
    }

    public static void overlay(VertexConsumer consumer, int u, int v)
    {
        consumer.overlayCoords(u, v);
    }

    public static void light(VertexConsumer consumer, int light)
    {
        consumer.uv2(light);
    }

    public static void light(VertexConsumer consumer, int u, int v)
    {
        consumer.uv2(u, v);
    }

    public static void normal(VertexConsumer consumer, float x, float y, float z)
    {
        consumer.normal(x, y, z);
    }

    public static void normal(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z)
    {
        consumer.normal(pose.normal(), x, y, z);
    }

    /** The vertex is whole. */
    public static void end(VertexConsumer consumer)
    {
        consumer.endVertex();
    }

    /** The whole vertex of an entity in one call, which some writers do faster. */
    public static void entity(VertexConsumer consumer, float x, float y, float z, int color, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z, (color >> 16 & 0xFF) / 255F, (color >> 8 & 0xFF) / 255F, (color & 0xFF) / 255F, (color >>> 24) / 255F, u, v, overlay, light, normalX, normalY, normalZ);
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color)
    {
        consumer.vertex(matrix, x, y, z).color(color).endVertex();
    }

    public static void positionColor(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha)
    {
        consumer.vertex(x, y, z).color(red, green, blue, alpha).endVertex();
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).endVertex();
    }

    public static void positionColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).endVertex();
    }

    public static void positionColorLight(VertexConsumer consumer, float x, float y, float z, int color, int light)
    {
        consumer.vertex(x, y, z).color(color).uv2(light).endVertex();
    }

    public static void positionColorLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, int light)
    {
        consumer.vertex(matrix, x, y, z).color(color).uv2(light).endVertex();
    }

    public static void positionColorNormal(VertexConsumer consumer, float x, float y, float z, int color, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z).color(color).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int color, float u, float v, int light)
    {
        consumer.vertex(matrix, x, y, z).color(color).uv(u, v).uv2(light).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(light).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(light).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(light).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int light, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(light).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(blockLight, skyLight).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(blockLight, skyLight).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float red, float green, float blue, float alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(blockLight, skyLight).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionColorTextureOverlayLightNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, int red, int green, int blue, int alpha, float u, float v, int overlay, int blockLight, int skyLight, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(matrix, x, y, z).color(red, green, blue, alpha).uv(u, v).overlayCoords(overlay).uv2(blockLight, skyLight).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionTexture(VertexConsumer consumer, float x, float y, float z, float u, float v)
    {
        consumer.vertex(x, y, z).uv(u, v).endVertex();
    }

    public static void positionTexture(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).endVertex();
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, int color)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).color(color).endVertex();
    }

    public static void positionTextureColor(VertexConsumer consumer, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha)
    {
        consumer.vertex(x, y, z).uv(u, v).color(red, green, blue, alpha).endVertex();
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).color(red, green, blue, alpha).endVertex();
    }

    public static void positionTextureColor(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, int red, int green, int blue, int alpha)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).color(red, green, blue, alpha).endVertex();
    }

    public static void positionTextureColorLight(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha, int light)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).color(red, green, blue, alpha).uv2(light).endVertex();
    }

    public static void positionTextureColorNormal(VertexConsumer consumer, Matrix4f matrix, float x, float y, float z, float u, float v, float red, float green, float blue, float alpha, float normalX, float normalY, float normalZ)
    {
        consumer.vertex(matrix, x, y, z).uv(u, v).color(red, green, blue, alpha).normal(normalX, normalY, normalZ).endVertex();
    }

    public static void positionTextureOverlay(VertexConsumer consumer, float x, float y, float z, float u, float v, int overlay)
    {
        consumer.vertex(x, y, z).uv(u, v).overlayCoords(overlay).endVertex();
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

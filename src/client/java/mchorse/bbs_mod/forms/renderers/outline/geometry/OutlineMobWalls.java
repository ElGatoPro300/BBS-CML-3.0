package mchorse.bbs_mod.forms.renderers.outline.geometry;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.BufferRenderer;
import net.minecraft.client.render.BuiltBuffer;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The walls of the outline of a flat part of a mob. The outline of a flat part is a sheet with the shape of its silhouette grown by the width (the pass of the flat forms),
 * which a cube would have walls around; here the walls follow the boundary of that shape ({@link OutlineMobContour}), so the outline shows from the side, also around the
 * edges of the shape that are inside the rectangle of the texture. The texels of the texture are read once for each texture of the game and kept. Render thread only.
 */
final class OutlineMobWalls
{
    /** A texel with less alpha than this is not drawn by the body (its shader discards it). */
    private static final int ALPHA_THRESHOLD = 26;
    private static final int KEPT_TEXTURES = 8;
    private static final int KEPT_CONTOURS = 64;

    private static final Map<Integer, Alpha> ALPHAS = new LinkedHashMap<>(KEPT_TEXTURES, 0.75F, true);
    private static final Map<List<Object>, float[]> CONTOURS = new LinkedHashMap<>(KEPT_CONTOURS, 0.75F, true);

    /** The alpha of the texels of a texture, a byte each. */
    private record Alpha(int width, int height, byte[] values)
    {}

    private OutlineMobWalls()
    {}

    /**
     * The segments of the boundary of the outline of a rectangle, in the coordinates of the rectangle.
     *
     * @param quadXY the corners of the rectangle: top left, top right, bottom left, bottom right (the first edge is the one the u runs along)
     * @param uvXY   the UV of the same corners
     * @param grow   the width, in the units of the rectangle
     * @return four floats a segment, or an empty array when the shape cannot be found (the texture cannot be read, or its v does not run along the second edge)
     */
    static float[] contour(OutlineFlatImage image, float[] quadXY, float[] uvXY, float grow)
    {
        float du = uvXY[2] - uvXY[0];
        float dv = uvXY[5] - uvXY[1];
        float dx = quadXY[2] - quadXY[0];
        float dy = quadXY[5] - quadXY[1];

        /* The texels of the region the rectangle shows: u runs along the first edge and v along the second */
        if (Math.abs(du) < 1.0E-7F || Math.abs(dv) < 1.0E-7F || Math.abs(dx) < 1.0E-7F || Math.abs(dy) < 1.0E-7F || Math.abs(uvXY[3] - uvXY[1]) > 1.0E-6F || Math.abs(uvXY[4] - uvXY[0]) > 1.0E-6F)
        {
            return new float[0];
        }

        List<Object> key = List.of(image.id, image.width, image.height, uvXY[0], uvXY[1], uvXY[2], uvXY[5], quadXY[0], quadXY[1], quadXY[2], quadXY[5], grow);
        float[] kept = CONTOURS.get(key);

        if (kept != null)
        {
            return kept;
        }

        Alpha alpha = alphaOf(image);

        if (alpha == null)
        {
            return new float[0];
        }

        int x0 = Math.max(0, (int) Math.floor(Math.min(uvXY[0], uvXY[2]) * alpha.width() + 1.0E-3F));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(uvXY[0], uvXY[2]) * alpha.width() - 1.0E-3F));
        int y0 = Math.max(0, (int) Math.floor(Math.min(uvXY[1], uvXY[5]) * alpha.height() + 1.0E-3F));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(uvXY[1], uvXY[5]) * alpha.height() - 1.0E-3F));
        int width = x1 - x0;
        int height = y1 - y0;

        if (width <= 0 || height <= 0)
        {
            return new float[0];
        }

        boolean[] opaque = new boolean[width * height];

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                opaque[y * width + x] = (alpha.values()[(y0 + y) * alpha.width() + x0 + x] & 255) >= ALPHA_THRESHOLD;
            }
        }

        /* A texel in the units of the rectangle, with the sign of the way the texture runs along each edge */
        float texelX = dx / (du * alpha.width());
        float texelY = dy / (dv * alpha.height());
        float[] segments = OutlineMobContour.boundary(opaque, width, height, grow / Math.abs(texelX), grow / Math.abs(texelY));

        /* Texels of the region to the coordinates of the rectangle: the texel at u = x / W is at the first corner plus the way from its u */
        for (int i = 0; i < segments.length; i += 2)
        {
            float u = (x0 + segments[i]) / alpha.width();
            float v = (y0 + segments[i + 1]) / alpha.height();

            segments[i] = quadXY[0] + (u - uvXY[0]) / du * dx;
            segments[i + 1] = quadXY[1] + (v - uvXY[1]) / dv * dy;
        }

        if (CONTOURS.size() >= KEPT_CONTOURS)
        {
            CONTOURS.remove(CONTOURS.keySet().iterator().next());
        }

        CONTOURS.put(key, segments);

        return segments;
    }

    /** @return the alpha of the texels of a texture of the game, read once and kept, or {@code null} when it cannot be read */
    private static Alpha alphaOf(OutlineFlatImage image)
    {
        Alpha kept = ALPHAS.get(image.id);

        if (kept != null && kept.width() == image.width && kept.height() == image.height)
        {
            return kept;
        }

        ByteBuffer buffer = MemoryUtil.memAlloc(image.width * image.height * 4);
        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

        try
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, image.id);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            byte[] values = new byte[image.width * image.height];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = buffer.get(i * 4 + 3);
            }

            Alpha alpha = new Alpha(image.width, image.height, values);

            if (ALPHAS.size() >= KEPT_TEXTURES)
            {
                ALPHAS.remove(ALPHAS.keySet().iterator().next());
            }

            ALPHAS.put(image.id, alpha);

            return alpha;
        }
        finally
        {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, previous);
            MemoryUtil.memFree(buffer);
        }
    }

    /** Forgets the texels and the contours that were read (the resources were reloaded). */
    static void clear()
    {
        ALPHAS.clear();
        CONTOURS.clear();
    }

    /**
     * Draws the walls of a layer: one quad for each segment, from {@code -depth} to {@code +depth} across the plane of the part, in the color of the layer.
     *
     * @param matrix   the one that takes the rectangle to the space of the draw
     * @param segments the boundary, in the coordinates of the rectangle
     * @param color    the color the vertices carry (the own program takes the rest from its uniforms)
     * @param light    the light of the layer, or the maximum when it is luminous
     */
    static void draw(ShaderProgram program, Matrix4f matrix, float[] segments, float depth, float[] color, int light, boolean luminous)
    {
        if (segments.length == 0)
        {
            return;
        }

        BufferBuilder builder = Tessellator.getInstance().begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL);
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        int r = channel(color[0]);
        int g = channel(color[1]);
        int b = channel(color[2]);
        int a = channel(color[3]);
        float[] corners = new float[12];

        for (int i = 0; i < segments.length; i += 4)
        {
            float x0 = segments[i];
            float y0 = segments[i + 1];
            float x1 = segments[i + 2];
            float y1 = segments[i + 3];

            /* The wall faces across its segment: its normal is in the plane of the part, perpendicular to the segment */
            normal.set(y1 - y0, -(x1 - x0), 0F);

            if (normal.lengthSquared() > 0F)
            {
                normal.normalize();
            }

            matrix.transformDirection(normal).normalize();

            corners[0] = x0;
            corners[1] = y0;
            corners[2] = -depth;
            corners[3] = x1;
            corners[4] = y1;
            corners[5] = -depth;
            corners[6] = x1;
            corners[7] = y1;
            corners[8] = depth;
            corners[9] = x0;
            corners[10] = y0;
            corners[11] = depth;

            /* Two triangles; both sides are drawn (the culling is off) */
            for (int corner : new int[] {0, 1, 2, 0, 2, 3})
            {
                position.set(corners[corner * 3], corners[corner * 3 + 1], corners[corner * 3 + 2]);
                matrix.transformPosition(position);

                builder.vertex(position.x, position.y, position.z)
                    .color(r, g, b, a)
                    .texture(0F, 0F)
                    .overlay(OverlayTexture.DEFAULT_UV)
                    .light(luminous ? LightmapTextureManager.MAX_LIGHT_COORDINATE : light)
                    .normal(luminous ? 0F : normal.x, luminous ? 1F : normal.y, luminous ? 0F : normal.z);
            }
        }

        BuiltBuffer built = builder.endNullable();

        if (built == null)
        {
            return;
        }

        RenderSystem.setShader(() -> program);
        RenderSystem.disableCull();

        LightmapTextureManager manager = MinecraftClient.getInstance().gameRenderer.getLightmapTextureManager();

        if (!luminous)
        {
            manager.enable();
        }

        try
        {
            BufferRenderer.drawWithGlobalProgram(built);
        }
        finally
        {
            if (!luminous)
            {
                manager.disable();
            }

            RenderSystem.enableCull();
        }
    }

    private static int channel(float value)
    {
        return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
    }
}

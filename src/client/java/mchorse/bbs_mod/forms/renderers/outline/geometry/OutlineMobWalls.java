package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.client.render.Tesselator;
import mchorse.bbs_mod.client.renderer.LightTexture;
import mchorse.bbs_mod.forms.renderers.emission.FramebufferEmission;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ImmediateDraw;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.utils.resources.Pixels;

import net.minecraft.client.renderer.texture.OverlayTexture;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.backend.opengl.GlProgram;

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
    private static final Map<List<Object>, Shape> CONTOURS = new LinkedHashMap<>(KEPT_CONTOURS, 0.75F, true);


    /** The alpha of the texels of a texture, a byte each. */
    private record Alpha(int width, int height, byte[] values)
    {}


    /** The boundary of the outline of a rectangle (the walls) and its area (the sheet), in the coordinates of the rectangle: four floats a segment or a rectangle. */
    record Shape(float[] segments, float[] rects)
    {
        static final Shape EMPTY = new Shape(new float[0], new float[0]);
    }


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
        return shape(image, quadXY, uvXY, grow, false).segments();
    }


    /** @param hollow whether the sheet leaves out the texels of the part themselves (a form that is translucent) */
    static Shape shape(OutlineFlatImage image, float[] quadXY, float[] uvXY, float grow, boolean hollow)
    {
        float du = uvXY[2] - uvXY[0];
        float dv = uvXY[5] - uvXY[1];
        float dx = quadXY[2] - quadXY[0];
        float dy = quadXY[5] - quadXY[1];


        /* The texels of the region the rectangle shows: u runs along the first edge and v along the second */
        if (Math.abs(du) < 1.0E-7F || Math.abs(dv) < 1.0E-7F || Math.abs(dx) < 1.0E-7F || Math.abs(dy) < 1.0E-7F || Math.abs(uvXY[3] - uvXY[1]) > 1.0E-6F || Math.abs(uvXY[4] - uvXY[0]) > 1.0E-6F)
        {
            return Shape.EMPTY;
        }


        List<Object> key = List.of(image.id, image.width, image.height, uvXY[0], uvXY[1], uvXY[2], uvXY[5], quadXY[0], quadXY[1], quadXY[2], quadXY[5], grow, hollow);
        Shape kept = CONTOURS.get(key);


        if (kept != null)
        {
            return kept;
        }


        Alpha alpha = alphaOf(image);


        if (alpha == null)
        {
            return Shape.EMPTY;
        }


        int x0 = Math.max(0, (int) Math.floor(Math.min(uvXY[0], uvXY[2]) * alpha.width() + 1.0E-3F));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(uvXY[0], uvXY[2]) * alpha.width() - 1.0E-3F));
        int y0 = Math.max(0, (int) Math.floor(Math.min(uvXY[1], uvXY[5]) * alpha.height() + 1.0E-3F));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(uvXY[1], uvXY[5]) * alpha.height() - 1.0E-3F));
        int width = x1 - x0;
        int height = y1 - y0;


        if (width <= 0 || height <= 0)
        {
            return Shape.EMPTY;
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
        float[] rects = OutlineMobContour.rects(opaque, width, height, grow / Math.abs(texelX), grow / Math.abs(texelY), hollow);


        /* Texels of the region to the coordinates of the rectangle: the texel at u = x / W is at the first corner plus the way from its u */
        for (float[] points : new float[][] {segments, rects})
        {
            for (int i = 0; i < points.length; i += 2)
            {
                float u = (x0 + points[i]) / alpha.width();
                float v = (y0 + points[i + 1]) / alpha.height();


                points[i] = quadXY[0] + (u - uvXY[0]) / du * dx;
                points[i + 1] = quadXY[1] + (v - uvXY[1]) / dv * dy;
            }
        }


        /* A mapping that mirrors one axis (the texture runs against the rectangle in one) turns the segments around: they run the other way so the normal still points outward */
        if (texelX * texelY < 0F)
        {
            for (int i = 0; i + 3 < segments.length; i += 4)
            {
                float x = segments[i];
                float y = segments[i + 1];


                segments[i] = segments[i + 2];
                segments[i + 1] = segments[i + 3];
                segments[i + 2] = x;
                segments[i + 3] = y;
            }
        }


        Shape shape = new Shape(segments, rects);


        if (CONTOURS.size() >= KEPT_CONTOURS)
        {
            CONTOURS.remove(CONTOURS.keySet().iterator().next());
        }


        CONTOURS.put(key, shape);


        return shape;
    }


    /** @return the alpha of the texels of a texture of the game, read once and kept, or {@code null} when it cannot be read */
    private static Alpha alphaOf(OutlineFlatImage image)
    {
        Alpha kept = ALPHAS.get(image.id);


        if (kept != null && kept.width() == image.width && kept.height() == image.height)
        {
            return kept;
        }


        if (!GlState.isOpenGl())
        {
            Pixels pixels = Texture.pixelsFromGpuTexture(GpuTextureRegistry.resolveTexture(image.id));

            if (pixels == null)
            {
                return new Alpha(0, 0, new byte[0]);
            }

            try
            {
                ByteBuffer data = pixels.getBuffer();
                byte[] values = new byte[pixels.width * pixels.height];

                for (int i = 0; i < values.length; i++)
                {
                    values[i] = data.get(i * 4 + 3);
                }

                Alpha alpha = new Alpha(pixels.width, pixels.height, values);

                if (ALPHAS.size() >= KEPT_TEXTURES)
                {
                    ALPHAS.remove(ALPHAS.keySet().iterator().next());
                }

                ALPHAS.put(image.id, alpha);

                return alpha;
            }
            finally
            {
                pixels.delete();
            }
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
     * @param toForm   from the space of the draw to the one of the form, which the side of a wall (the Faces mode) is found in
     * @param faces    whether the Faces mode is on: the own program reads the side from the u, a shader pack from the color of the vertices ({@code sideColors}, four floats a side)
     */
    static void draw(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] segments, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors)
    {
        draw(program, matrix, toForm, segments, depth, color, light, luminous, faces, sideColors, null);
    }


    /**
     * The coordinate along a gradient for the texture that holds it: the program of a shader pack reads the UV and the color of the vertices only, so a gradient is given to it
     * as the coordinate of its row at the point (the plane of the part: the depth of a layer is too small to matter), in the middle of the 512x1 texture.
     *
     * @param row the row of the coordinate for the position in the rectangle of the part (see {@code OutlineGradientPaint#row})
     */
    static Uv along(Vector4f row)
    {
        return new Uv()
        {
            @Override
            public float u(float x, float y)
            {
                return row.x * x + row.y * y + row.w;
            }


            @Override
            public float v(float x, float y)
            {
                return 0.5F;
            }
        };
    }


    /** @param uv the coordinates of the texture of each corner, or {@code null} for walls that read none */
    static void draw(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] segments, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors, Uv uv)
    {
        draw(program, matrix, toForm, segments, depth, color, light, luminous, faces, sideColors, uv, null);
    }


    /** @param normals the matrix the normals are taken to the space of the draw with (the normal matrix of the stack, which is what lights the form), or {@code null} for {@code matrix} */
    static void draw(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] segments, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors, Uv uv, Matrix4f normals)
    {
        if (segments.length == 0)
        {
            return;
        }


        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        boolean upNormals = OutlineGeometryPaint.upNormals(luminous);
        boolean mirrored = matrix.determinant() < 0F;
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


            /* The side of the wall in the space of the form: top is up, the horizontal ones by where the normal points (as the shells of the cuboids). It is taken with the same matrix as the
             * way back to the form (a normal matrix that lacks part of the matrix, as the one of a billboard does, would give the sides of another orientation) */
            int side = faces ? sideOf(toForm, matrix.transformDirection(new Vector3f(normal)).normalize()) : 0;


            (normals == null ? matrix : normals).transformDirection(normal).normalize();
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


            /* Two triangles for each side of the wall. In the Faces mode the culling is on and each side is its own surface: the inner one (seen from the other side of the part, as the faces of the
             * box of a shell are) has the color of the side the wall is on, and the outer one (seen from outside, where a shell would show nothing) the color of the opposite side, which is what
             * is behind it. So no wall disappears and the colors change with where the form is looked at. Otherwise both sides are one draw (the culling is off). */
            for (int pass = 0; pass < (faces ? 2 : 1); pass++)
            {
                int shown = pass == 0 ? side : opposite(side);
                boolean inner = faces && pass == 0;
                int wr = r;
                int wg = g;
                int wb = b;
                int wa = a;


                if (faces && sideColors != null)
                {
                    wr = channel(sideColors[shown * 4]);
                    wg = channel(sideColors[shown * 4 + 1]);
                    wb = channel(sideColors[shown * 4 + 2]);
                    wa = channel(sideColors[shown * 4 + 3]);
                }


                /* The front of a triangle is its outer side with the order 0, 1, 2 (when the matrix does not mirror), and its inner side with the other */
                boolean reversed = faces && inner != mirrored;


                for (int corner : reversed ? new int[] {0, 2, 1, 0, 3, 2} : new int[] {0, 1, 2, 0, 2, 3})
                {
                    position.set(corners[corner * 3], corners[corner * 3 + 1], corners[corner * 3 + 2]);
                    matrix.transformPosition(position);

                    builder.addVertex(position.x, position.y, position.z)
                        .setColor(wr, wg, wb, wa)
                        .setUv((uv == null ? 0F : uv.u(corners[corner * 3], corners[corner * 3 + 1])) + (faces && sideColors == null ? 2F * shown : 0F), uv == null ? 0F : uv.v(corners[corner * 3], corners[corner * 3 + 1]))
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(luminous ? LightTexture.FULL_BRIGHT : light)
                        .setNormal(upNormals ? 0F : normal.x, upNormals ? 1F : normal.y, upNormals ? 0F : normal.z);
                }
            }
        }


        MeshData built = builder.build();


        if (built == null)
        {
            return;
        }


        if (faces)
        {
            GlState._enableCull();
        }
        else
        {
            GlState._disableCull();
        }


        

        if (!luminous)
        {
        }


        boolean hidden = OutlineGeometryPaint.groupMask(program);


        try
        {
            FramebufferEmission.onProgram(program);
            ImmediateDraw.draw(built, BBSShaders.pipelineOf(program), program, true);
            FramebufferEmission.afterDraw();
        }
        finally
        {
            if (hidden)
            {
                OutlineGeometryPaint.groupMaskOff(program);
            }


            if (!luminous)
            {
            }


            GlState._enableCull();
        }
    }


    /**
     * The sheet of the outline of a part as triangles in the space of the draw, with their normals, for the glint: the same two layers the color is drawn with
     * ({@link #drawSheet}), at the same depth and wound the same way, so the glint passes the depth test where the color wrote its depth (a layer in the plane of the part
     * itself would fight with the body) and, drawn with culling on, shows each layer from its own side.
     *
     * @param depth      how far each layer stands from the plane of the part
     * @param uvPerBlock the UV of the glint that a block of the part covers (the program of a shader pack reads the UV only: the sheet gives it its place on the part, as the UV of a skin does)
     * @return {@code positions} and {@code normals} (three floats a vertex) and {@code uvs} (two)
     */
    static float[][] sheetMesh(Matrix4f matrix, float[] rects, float depth, float uvPerBlock)
    {
        return sheetMesh(matrix, rects, depth, uvPerBlock, -1);
    }


    /**
     * @param only the one layer of the two to make (0 the one at {@code -depth}, 1 the one at {@code +depth}), or -1 for both: a glint over the far layer alone cannot show the one that is
     *             not seen, whatever the culling does
     */
    static float[][] sheetMesh(Matrix4f matrix, float[] rects, float depth, float uvPerBlock, int only)
    {
        int[] order = {0, 1, 2, 0, 2, 3};
        float[] positions = new float[rects.length / 4 * order.length * 3 * (only < 0 ? 2 : 1)];
        float[] normals = new float[positions.length];
        float[] uvs = new float[positions.length / 3 * 2];
        Vector3f position = new Vector3f();
        boolean mirrored = matrix.determinant() < 0F;
        int at = 0;


        for (int layer = 0; layer < 2; layer++)
        {
            if (only >= 0 && layer != only)
            {
                continue;
            }


            float z = layer == 0 ? -depth : depth;
            Vector3f normal = matrix.transformDirection(new Vector3f(0F, 0F, layer == 0 ? 1F : -1F)).normalize();
            boolean reverse = (layer == 1) != mirrored;


            for (int i = 0; i < rects.length; i += 4)
            {
                float[] corners = {rects[i], rects[i + 1], rects[i + 2], rects[i + 1], rects[i + 2], rects[i + 3], rects[i], rects[i + 3]};


                for (int k = 0; k < order.length; k++)
                {
                    int corner = order[reverse ? order.length - 1 - k : k];


                    matrix.transformPosition(position.set(corners[corner * 2], corners[corner * 2 + 1], z));
                    positions[at * 3] = position.x;
                    positions[at * 3 + 1] = position.y;
                    positions[at * 3 + 2] = position.z;
                    normals[at * 3] = normal.x;
                    normals[at * 3 + 1] = normal.y;
                    normals[at * 3 + 2] = normal.z;
                    uvs[at * 2] = corners[corner * 2] * uvPerBlock;
                    uvs[at * 2 + 1] = corners[corner * 2 + 1] * uvPerBlock;
                    at += 1;
                }
            }
        }


        return new float[][] {positions, normals, uvs};
    }


    /**
     * The walls along the boundary as triangles in the space of the draw, with their normals, for the glint: one quad a segment, from {@code -depth} to {@code +depth}.
     *
     * @param uvPerBlock the UV of the glint that a block of the part covers (see {@link #sheetMesh}): along the wall and across it
     * @return {@code positions} and {@code normals} (three floats a vertex) and {@code uvs} (two)
     */
    static float[][] wallMesh(Matrix4f matrix, float[] segments, float depth, float uvPerBlock)
    {
        return wallMesh(matrix, segments, depth, uvPerBlock, false);
    }


    /**
     * @param planar whether the UV are the position in the plane of the part (as the UV of its sheet), so a pattern that runs over the sheet goes on over the wall without a jump at
     *               the edge; false: along the wall and across it (the depth)
     */
    static float[][] wallMesh(Matrix4f matrix, float[] segments, float depth, float uvPerBlock, boolean planar)
    {
        int[] order = {0, 1, 2, 0, 2, 3};
        float[] positions = new float[segments.length / 4 * order.length * 3];
        float[] normals = new float[positions.length];
        float[] uvs = new float[positions.length / 3 * 2];
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        int at = 0;


        for (int i = 0; i < segments.length; i += 4)
        {
            float x0 = segments[i];
            float y0 = segments[i + 1];
            float x1 = segments[i + 2];
            float y1 = segments[i + 3];
            float[] corners = {x0, y0, -depth, x1, y1, -depth, x1, y1, depth, x0, y0, depth};


            normal.set(y1 - y0, -(x1 - x0), 0F);


            if (normal.lengthSquared() > 0F)
            {
                normal.normalize();
            }


            float planarX = normal.x;
            float planarY = normal.y;


            matrix.transformDirection(normal).normalize();


            for (int corner : order)
            {
                matrix.transformPosition(position.set(corners[corner * 3], corners[corner * 3 + 1], corners[corner * 3 + 2]));
                positions[at * 3] = position.x;
                positions[at * 3 + 1] = position.y;
                positions[at * 3 + 2] = position.z;
                normals[at * 3] = normal.x;
                normals[at * 3 + 1] = normal.y;
                normals[at * 3 + 2] = normal.z;


                /* Along the wall (its x or its y, whichever it runs along) and across it (the depth) */
                if (planar)
                {
                    /* The wall unfolded into the plane of the part: its edge is where the sheet is, and across its thickness it goes on over the edge (the normal of the segment times
                     * the depth), so a pattern that runs over the sheet runs over the wall too */
                    uvs[at * 2] = (corners[corner * 3] + planarX * corners[corner * 3 + 2]) * uvPerBlock;
                    uvs[at * 2 + 1] = (corners[corner * 3 + 1] + planarY * corners[corner * 3 + 2]) * uvPerBlock;
                }
                else
                {
                    uvs[at * 2] = (corners[corner * 3] + corners[corner * 3 + 1]) * uvPerBlock;
                    uvs[at * 2 + 1] = corners[corner * 3 + 2] * uvPerBlock;
                }


                at += 1;
            }
        }


        return new float[][] {positions, normals, uvs};
    }


    /**
     * Draws the sheet of the outline of a part: the area of its grown shape, as two layers a little apart across the plane of the part (the front and the back of the box
     * the flat forms use), each seen from inside only, so the one that is seen is the far one, as for a box; the Faces mode gives them the sides of their faces.
     *
     * @param depth how far each layer stands from the plane of the part
     */
    static void drawSheet(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] rects, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors)
    {
        drawSheet(program, matrix, toForm, rects, depth, color, light, luminous, faces, sideColors, null);
    }


    /** Where a point of the rectangle is in the texture a sheet is drawn with: the grown image of the part (see {@link OutlineFlatField}). */
    interface Uv
    {
        float u(float x, float y);


        float v(float x, float y);
    }


    /**
     * @param quadXY the corners of the rectangle of the part
     * @param uvXY   the UV of the same corners
     * @param field  the grown image the sheet is textured with
     * @return the way from a point of the rectangle to the texture of the field, or {@code null} when the corners do not run along the axes of the image
     */
    static Uv uvOf(float[] quadXY, float[] uvXY, OutlineFlatField.Result field)
    {
        float du = uvXY[2] - uvXY[0];
        float dv = uvXY[5] - uvXY[1];
        float dx = quadXY[2] - quadXY[0];
        float dy = quadXY[5] - quadXY[1];


        if (Math.abs(du) < 1.0E-7F || Math.abs(dv) < 1.0E-7F || Math.abs(dx) < 1.0E-7F || Math.abs(dy) < 1.0E-7F)
        {
            return null;
        }


        return new Uv()
        {
            @Override
            public float u(float x, float y)
            {
                return field.u(uvXY[0] + (x - quadXY[0]) / dx * du);
            }


            @Override
            public float v(float x, float y)
            {
                return field.v(uvXY[1] + (y - quadXY[1]) / dy * dv);
            }
        };
    }


    /** @param uv the coordinates of the texture of each corner, or {@code null} for a sheet that reads none */
    static void drawSheet(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] rects, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors, Uv uv)
    {
        drawSheet(program, matrix, toForm, rects, depth, color, light, luminous, faces, sideColors, uv, null);
    }


    /** @param normals as in {@link #draw} */
    static void drawSheet(GlProgram program, Matrix4f matrix, Matrix4f toForm, float[] rects, float depth, float[] color, int light, boolean luminous, boolean faces, float[] sideColors, Uv uv, Matrix4f normals)
    {
        if (rects.length == 0)
        {
            return;
        }


        BufferBuilder builder = Tesselator.getInstance().begin(PrimitiveTopology.TRIANGLES, DefaultVertexFormat.ENTITY);
        Vector3f position = new Vector3f();
        Vector3f normal = new Vector3f();
        boolean upNormals = OutlineGeometryPaint.upNormals(luminous);
        boolean mirrored = matrix.determinant() < 0F;
        int[] order = {0, 1, 2, 0, 2, 3};


        for (int layer = 0; layer < 2; layer++)
        {
            /* The layer at -depth is the front face of the box (seen from the +Z side), the one at +depth the back */
            float z = layer == 0 ? -depth : depth;
            Vector3f outward = (normals == null ? matrix : normals).transformDirection(new Vector3f(0F, 0F, layer == 0 ? -1F : 1F)).normalize();
            /* The side with the same matrix as the way back to the form (see draw) */
            int side = faces ? sideOf(toForm, matrix.transformDirection(new Vector3f(0F, 0F, layer == 0 ? -1F : 1F)).normalize()) : 0;
            int r = channel(color[0]);
            int g = channel(color[1]);
            int b = channel(color[2]);
            int a = channel(color[3]);


            if (faces && sideColors != null)
            {
                r = channel(sideColors[side * 4]);
                g = channel(sideColors[side * 4 + 1]);
                b = channel(sideColors[side * 4 + 2]);
                a = channel(sideColors[side * 4 + 3]);
            }


            /* The shell is wound inward: the layer at -depth is front facing from the +Z side, the other from the -Z side */
            boolean reverse = (layer == 1) != mirrored;


            normal.set(outward).negate();


            for (int i = 0; i < rects.length; i += 4)
            {
                float[] corners = {rects[i], rects[i + 1], rects[i + 2], rects[i + 1], rects[i + 2], rects[i + 3], rects[i], rects[i + 3]};


                for (int k = 0; k < order.length; k++)
                {
                    int corner = order[reverse ? order.length - 1 - k : k];


                    matrix.transformPosition(position.set(corners[corner * 2], corners[corner * 2 + 1], z));

                    builder.addVertex(position.x, position.y, position.z)
                        .setColor(r, g, b, a)
                        .setUv((uv == null ? 0F : uv.u(corners[corner * 2], corners[corner * 2 + 1])) + (faces && sideColors == null ? 2F * side : 0F), uv == null ? 0F : uv.v(corners[corner * 2], corners[corner * 2 + 1]))
                        .setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(luminous ? LightTexture.FULL_BRIGHT : light)
                        .setNormal(upNormals ? 0F : normal.x, upNormals ? 1F : normal.y, upNormals ? 0F : normal.z);
                }
            }
        }


        MeshData built = builder.build();


        if (built == null)
        {
            return;
        }


        GlState._enableCull();


        

        if (!luminous)
        {
        }


        boolean hidden = OutlineGeometryPaint.groupMask(program);


        try
        {
            FramebufferEmission.onProgram(program);
            ImmediateDraw.draw(built, BBSShaders.pipelineOf(program), program, true);
            FramebufferEmission.afterDraw();
        }
        finally
        {
            if (hidden)
            {
                OutlineGeometryPaint.groupMaskOff(program);
            }


            if (!luminous)
            {
            }
        }
    }


    /** The side of the Faces mode a direction points to in the space of the form: front, right, back, left, top, bottom. */
    /** @return the side across the part from a side (north and south, east and west, up and down) */
    private static int opposite(int side)
    {
        return side == 0 ? 2 : side == 2 ? 0 : side == 1 ? 3 : side == 3 ? 1 : side == 4 ? 5 : 4;
    }


    private static int sideOf(Matrix4f toForm, Vector3f direction)
    {
        Vector3f form = toForm.transformDirection(new Vector3f(direction));
        float x = Math.abs(form.x);
        float y = Math.abs(form.y);
        float z = Math.abs(form.z);


        if (x >= y && x >= z)
        {
            return form.x > 0F ? 1 : 3;
        }


        return y >= z ? (form.y > 0F ? 4 : 5) : (form.z > 0F ? 2 : 0);
    }


    private static int channel(float value)
    {
        return Math.max(0, Math.min(255, (int) (value * 255F + 0.5F)));
    }
}

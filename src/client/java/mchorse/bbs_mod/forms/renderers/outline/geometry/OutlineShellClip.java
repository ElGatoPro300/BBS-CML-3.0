package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;

import java.util.ArrayList;
import java.util.List;

/**
 * The part of a face of the shell that is made when the texture has transparent texels: the rectangles of the face, in its own coordinates
 * (s along the first side, t along the second, 0 to 1), whose texels are opaque, found row by row and joined when a row repeats the one above.
 * A face made only over them needs no discard by the texture in the program, so the color of the outline (a gradient as a texture, an effect)
 * is not drawn over a hole of the model. A face whose UV is not turned, or is turned a quarter, is cut; any other keeps its whole face.
 */
final class OutlineShellClip
{
    /** A texel with less alpha than this is not drawn by the body (its shader discards it). */
    private static final float ALPHA_THRESHOLD = 0.1F;
    private static final float EPSILON = 1.0E-5F;
    /** The setting that is used when it is not loaded. */
    private static final int DEFAULT_MAX_RECTS = 1024;

    private OutlineShellClip()
    {}

    /**
     * @param quad  the quad of the face, whose UV (0 to 1 over the texture) the texels are found by
     * @return the rectangles {@code {s0, s1, t0, t1}} to make; empty when no texel is opaque; {@code null} for the whole face (it is opaque, or
     *         cannot be cut)
     */
    static float[][] rects(ModelQuad quad, OutlineFaceSelection.Alpha alpha)
    {
        if (quad == null || quad.vertices.size() != 4 || alpha == null)
        {
            return null;
        }

        float[] u = new float[4];
        float[] v = new float[4];

        for (int i = 0; i < 4; i++)
        {
            u[i] = quad.vertices.get(i).uv.x * alpha.width();
            v[i] = quad.vertices.get(i).uv.y * alpha.height();
        }

        /* The u changes along the first side only and the v along the second only (a face that is not turned), or the other way round (turned a
         * quarter): the two ways a rectangle of texels is a rectangle of the face; any other face is left whole */
        boolean straight = Math.abs(u[0] - u[3]) <= EPSILON && Math.abs(u[1] - u[2]) <= EPSILON && Math.abs(v[0] - v[1]) <= EPSILON && Math.abs(v[3] - v[2]) <= EPSILON;
        boolean turned = Math.abs(u[0] - u[1]) <= EPSILON && Math.abs(u[3] - u[2]) <= EPSILON && Math.abs(v[0] - v[3]) <= EPSILON && Math.abs(v[1] - v[2]) <= EPSILON;

        if (!straight && !turned)
        {
            return null;
        }

        /* The u runs along the side {@code across} of the face (0: s, 1: t), from u[0] to the corner that ends that side, and the v along the other */
        float spanU = straight ? u[1] - u[0] : u[3] - u[0];
        float spanV = straight ? v[3] - v[0] : v[1] - v[0];

        if (Math.abs(spanU) < EPSILON || Math.abs(spanV) < EPSILON)
        {
            return null;
        }

        float endU = u[0] + spanU;
        float endV = v[0] + spanV;
        int x0 = Math.max(0, (int) Math.floor(Math.min(u[0], endU) + EPSILON));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(u[0], endU) - EPSILON));
        int y0 = Math.max(0, (int) Math.floor(Math.min(v[0], endV) + EPSILON));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(v[0], endV) - EPSILON));

        if (x1 <= x0 || y1 <= y0)
        {
            return null;
        }

        List<int[]> open = new ArrayList<>();
        List<int[]> done = new ArrayList<>();
        boolean opaque = true;

        for (int y = y0; y < y1; y++)
        {
            List<int[]> row = new ArrayList<>();
            int start = -1;

            for (int x = x0; x <= x1; x++)
            {
                boolean solid = x < x1 && alpha.at(x, y) >= ALPHA_THRESHOLD;

                opaque &= x >= x1 || solid;

                if (solid && start < 0)
                {
                    start = x;
                }
                else if (!solid && start >= 0)
                {
                    row.add(new int[] {start, x, y, y + 1});
                    start = -1;
                }
            }

            /* A run that repeats the one just above grows it down */
            List<int[]> next = new ArrayList<>();

            for (int[] run : row)
            {
                int[] above = null;

                for (int[] candidate : open)
                {
                    if (candidate[0] == run[0] && candidate[1] == run[1])
                    {
                        above = candidate;
                    }
                }

                if (above != null)
                {
                    above[3] = y + 1;
                    next.add(above);
                    open.remove(above);
                }
                else
                {
                    next.add(run);
                }
            }

            done.addAll(open);
            open = next;
        }

        done.addAll(open);

        if (opaque)
        {
            return null;
        }

        /* More rectangles than the setting allows and the face is cut to the box that holds them all instead (one rectangle), which is cheaper and still
         * leaves out the empty borders */
        if (done.size() > (BBSSettings.outlineClipRects == null ? DEFAULT_MAX_RECTS : BBSSettings.outlineClipRects.get()))
        {
            int[] box = {Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE};

            for (int[] run : done)
            {
                box[0] = Math.min(box[0], run[0]);
                box[1] = Math.max(box[1], run[1]);
                box[2] = Math.min(box[2], run[2]);
                box[3] = Math.max(box[3], run[3]);
            }

            done.clear();
            done.add(box);
        }

        float[][] rects = new float[done.size()][];

        for (int i = 0; i < rects.length; i++)
        {
            int[] run = done.get(i);
            /* The texels along the u and along the v, as the two directions of the face (the same ones when it is straight, swapped when turned) */
            float aa = (run[0] - u[0]) / spanU;
            float ab = (run[1] - u[0]) / spanU;
            float ba = (run[2] - v[0]) / spanV;
            float bb = (run[3] - v[0]) / spanV;
            float sa = straight ? aa : ba;
            float sb = straight ? ab : bb;
            float ta = straight ? ba : aa;
            float tb = straight ? bb : ab;

            rects[i] = new float[] {Math.max(0F, Math.min(1F, Math.min(sa, sb))), Math.max(0F, Math.min(1F, Math.max(sa, sb))), Math.max(0F, Math.min(1F, Math.min(ta, tb))), Math.max(0F, Math.min(1F, Math.max(ta, tb)))};
        }

        return rects;
    }

    /**
     * The parts of a face of a flat bone, as {@link #rects} gives them, with the opaque texels grown by the width: the outline of the part is its silhouette taken out by {@code grow} from
     * the edge of each texel (as the flat parts of a mob have it: {@link OutlineMobContour}), not the silhouette stretched from the center of the plane. The parts are between the corners of
     * the face as they are (not grown), and go past 0 and 1 where the growth goes past the face; the UV is extrapolated there.
     *
     * @param grow    the width, in model pixels
     * @param lengthS the length in model pixels of the first side of the face (corner 0 to corner 1)
     * @param lengthT the length of the second side (corner 0 to corner 3)
     * @return the parts {@code {s0, s1, t0, t1}}; empty when no texel is opaque; {@code null} when the face cannot be cut this way
     */
    static float[][] grownRects(ModelQuad quad, OutlineFaceSelection.Alpha alpha, float grow, float lengthS, float lengthT)
    {
        if (quad == null || quad.vertices.size() != 4 || alpha == null)
        {
            return null;
        }

        float[] u = new float[4];
        float[] v = new float[4];

        for (int i = 0; i < 4; i++)
        {
            u[i] = quad.vertices.get(i).uv.x * alpha.width();
            v[i] = quad.vertices.get(i).uv.y * alpha.height();
        }

        boolean straight = Math.abs(u[0] - u[3]) <= EPSILON && Math.abs(u[1] - u[2]) <= EPSILON && Math.abs(v[0] - v[1]) <= EPSILON && Math.abs(v[3] - v[2]) <= EPSILON;
        boolean turned = Math.abs(u[0] - u[1]) <= EPSILON && Math.abs(u[3] - u[2]) <= EPSILON && Math.abs(v[0] - v[3]) <= EPSILON && Math.abs(v[1] - v[2]) <= EPSILON;

        if (!straight && !turned)
        {
            return null;
        }

        float spanU = straight ? u[1] - u[0] : u[3] - u[0];
        float spanV = straight ? v[3] - v[0] : v[1] - v[0];

        if (Math.abs(spanU) < EPSILON || Math.abs(spanV) < EPSILON || lengthS <= 0F || lengthT <= 0F)
        {
            return null;
        }

        float endU = u[0] + spanU;
        float endV = v[0] + spanV;
        int x0 = Math.max(0, (int) Math.floor(Math.min(u[0], endU) + EPSILON));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(u[0], endU) - EPSILON));
        int y0 = Math.max(0, (int) Math.floor(Math.min(v[0], endV) + EPSILON));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(v[0], endV) - EPSILON));
        int width = x1 - x0;
        int height = y1 - y0;

        if (width <= 0 || height <= 0)
        {
            return null;
        }

        boolean[] opaque = new boolean[width * height];

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                opaque[y * width + x] = alpha.at(x0 + x, y0 + y) >= ALPHA_THRESHOLD;
            }
        }

        /* How long a texel is in model pixels along the u and along the v: the width is that many texels */
        float perU = (straight ? lengthS : lengthT) / Math.abs(spanU);
        float perV = (straight ? lengthT : lengthS) / Math.abs(spanV);
        float[] cells = OutlineMobContour.rects(opaque, width, height, grow / perU, grow / perV, false);
        float[][] rects = new float[cells.length / 4][];

        for (int i = 0; i < rects.length; i++)
        {
            float aa = (x0 + cells[i * 4] - u[0]) / spanU;
            float ab = (x0 + cells[i * 4 + 2] - u[0]) / spanU;
            float ba = (y0 + cells[i * 4 + 1] - v[0]) / spanV;
            float bb = (y0 + cells[i * 4 + 3] - v[0]) / spanV;
            float sa = straight ? aa : ba;
            float sb = straight ? ab : bb;
            float ta = straight ? ba : aa;
            float tb = straight ? bb : ab;

            rects[i] = new float[] {Math.min(sa, sb), Math.max(sa, sb), Math.min(ta, tb), Math.max(ta, tb)};
        }

        /* More parts than the setting allows: the face is cut to the box that holds them all (one part), as {@link #rects} does */
        if (rects.length > (BBSSettings.outlineClipRects == null ? DEFAULT_MAX_RECTS : BBSSettings.outlineClipRects.get()))
        {
            float[] box = {Float.MAX_VALUE, -Float.MAX_VALUE, Float.MAX_VALUE, -Float.MAX_VALUE};

            for (float[] rect : rects)
            {
                box[0] = Math.min(box[0], rect[0]);
                box[1] = Math.max(box[1], rect[1]);
                box[2] = Math.min(box[2], rect[2]);
                box[3] = Math.max(box[3], rect[3]);
            }

            return new float[][] {box};
        }

        return rects;
    }

    /**
     * An opaque texel of a face, as the UV of its center (0 to 1 over the texture), the nearest one to the center of the face; {@code null} when the face has none or cannot be read. A
     * program that cuts by the texture it has bound (the one of a shader pack) discards the transparent texels, which the ring of a flat bone made past the edge of the texels would
     * lie on: the UV of that ring is this one, so the texture does not cut it.
     */
    static float[] anchor(ModelQuad quad, OutlineFaceSelection.Alpha alpha)
    {
        if (quad == null || quad.vertices.size() != 4 || alpha == null)
        {
            return null;
        }

        float minU = Float.MAX_VALUE;
        float maxU = -Float.MAX_VALUE;
        float minV = Float.MAX_VALUE;
        float maxV = -Float.MAX_VALUE;

        for (int i = 0; i < 4; i++)
        {
            float u = quad.vertices.get(i).uv.x * alpha.width();
            float v = quad.vertices.get(i).uv.y * alpha.height();

            minU = Math.min(minU, u);
            maxU = Math.max(maxU, u);
            minV = Math.min(minV, v);
            maxV = Math.max(maxV, v);
        }

        int x0 = Math.max(0, (int) Math.floor(minU + EPSILON));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(maxU - EPSILON));
        int y0 = Math.max(0, (int) Math.floor(minV + EPSILON));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(maxV - EPSILON));
        float centerX = (minU + maxU) / 2F;
        float centerY = (minV + maxV) / 2F;
        float best = Float.MAX_VALUE;
        float[] anchor = null;

        for (int y = y0; y < y1; y++)
        {
            for (int x = x0; x < x1; x++)
            {
                float distance = (x + 0.5F - centerX) * (x + 0.5F - centerX) + (y + 0.5F - centerY) * (y + 0.5F - centerY);

                if (distance < best && alpha.at(x, y) >= ALPHA_THRESHOLD)
                {
                    best = distance;
                    anchor = new float[] {(x + 0.5F) / alpha.width(), (y + 0.5F) / alpha.height()};
                }
            }
        }

        return anchor;
    }

    /**
     * The walls of a flat bone: the contour of its opaque texels grown by the width, all of it (the holes inside the part as well as the outer edge), as segments in the coordinates {@code s}
     * and {@code t} of the face (as {@link #grownRects} gives the parts), each with the direction that points out of the shape.
     *
     * @return {@code {s0, t0, s1, t1, outS, outT}} for each segment (the direction is a vector, not normalized); empty when no texel is opaque; {@code null} when the face cannot be read this way
     */
    static float[][] grownWalls(ModelQuad quad, OutlineFaceSelection.Alpha alpha, float grow, float lengthS, float lengthT)
    {
        if (quad == null || quad.vertices.size() != 4 || alpha == null)
        {
            return null;
        }

        float[] u = new float[4];
        float[] v = new float[4];

        for (int i = 0; i < 4; i++)
        {
            u[i] = quad.vertices.get(i).uv.x * alpha.width();
            v[i] = quad.vertices.get(i).uv.y * alpha.height();
        }

        boolean straight = Math.abs(u[0] - u[3]) <= EPSILON && Math.abs(u[1] - u[2]) <= EPSILON && Math.abs(v[0] - v[1]) <= EPSILON && Math.abs(v[3] - v[2]) <= EPSILON;
        boolean turned = Math.abs(u[0] - u[1]) <= EPSILON && Math.abs(u[3] - u[2]) <= EPSILON && Math.abs(v[0] - v[3]) <= EPSILON && Math.abs(v[1] - v[2]) <= EPSILON;

        if (!straight && !turned)
        {
            return null;
        }

        float spanU = straight ? u[1] - u[0] : u[3] - u[0];
        float spanV = straight ? v[3] - v[0] : v[1] - v[0];

        if (Math.abs(spanU) < EPSILON || Math.abs(spanV) < EPSILON || lengthS <= 0F || lengthT <= 0F)
        {
            return null;
        }

        int x0 = Math.max(0, (int) Math.floor(Math.min(u[0], u[0] + spanU) + EPSILON));
        int x1 = Math.min(alpha.width(), (int) Math.ceil(Math.max(u[0], u[0] + spanU) - EPSILON));
        int y0 = Math.max(0, (int) Math.floor(Math.min(v[0], v[0] + spanV) + EPSILON));
        int y1 = Math.min(alpha.height(), (int) Math.ceil(Math.max(v[0], v[0] + spanV) - EPSILON));
        int width = x1 - x0;
        int height = y1 - y0;

        if (width <= 0 || height <= 0)
        {
            return null;
        }

        boolean[] opaque = new boolean[width * height];

        for (int y = 0; y < height; y++)
        {
            for (int x = 0; x < width; x++)
            {
                opaque[y * width + x] = alpha.at(x0 + x, y0 + y) >= ALPHA_THRESHOLD;
            }
        }

        float perU = (straight ? lengthS : lengthT) / Math.abs(spanU);
        float perV = (straight ? lengthT : lengthS) / Math.abs(spanV);
        float[] segments = OutlineMobContour.boundary(opaque, width, height, grow / perU, grow / perV);
        float[][] walls = new float[segments.length / 4][];

        for (int i = 0; i < walls.length; i++)
        {
            float ax = segments[i * 4];
            float ay = segments[i * 4 + 1];
            float bx = segments[i * 4 + 2];
            float by = segments[i * 4 + 3];
            /* The direction out of the shape, in texels, is perpendicular to the segment (see OutlineMobContour#boundary) */
            float outX = by - ay;
            float outY = ax - bx;
            float fromAU = (x0 + ax - u[0]) / spanU;
            float fromAV = (y0 + ay - v[0]) / spanV;
            float fromBU = (x0 + bx - u[0]) / spanU;
            float fromBV = (y0 + by - v[0]) / spanV;
            float outU = outX / spanU;
            float outV = outY / spanV;

            walls[i] = new float[] {
                straight ? fromAU : fromAV, straight ? fromAV : fromAU, straight ? fromBU : fromBV, straight ? fromBV : fromBU,
                straight ? outU : outV, straight ? outV : outU
            };
        }

        return walls;
    }
}

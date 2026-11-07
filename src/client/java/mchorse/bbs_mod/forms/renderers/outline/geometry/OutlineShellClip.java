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
}

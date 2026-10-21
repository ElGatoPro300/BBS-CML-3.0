package mchorse.bbs_mod.rendering.armor;

import java.util.ArrayList;
import java.util.List;

/**
 * Covers the opaque texels of a region of a texture with as few rectangles as possible, so that a glint can be
 * drawn only where an armor texture has something. Pure Java: the adapter reads the alpha of the texture and builds
 * the quads.
 */
public final class GlintTexelRects
{
    private GlintTexelRects()
    {}

    /**
     * @param opaque one flag per texel, row by row, {@code width * height} of them
     * @return rectangles as {@code {x0, y0, x1, y1}} (end exclusive) inside the region, covering every opaque texel
     *         of the region exactly once and no other
     */
    public static List<int[]> merge(boolean[] opaque, int width, int height, int x0, int y0, int x1, int y1)
    {
        List<int[]> rects = new ArrayList<>();
        boolean[] done = new boolean[opaque.length];

        for (int y = Math.max(0, y0); y < Math.min(height, y1); y++)
        {
            for (int x = Math.max(0, x0); x < Math.min(width, x1); x++)
            {
                if (!opaque[y * width + x] || done[y * width + x])
                {
                    continue;
                }

                int ex = x;

                while (ex + 1 < Math.min(width, x1) && opaque[y * width + ex + 1] && !done[y * width + ex + 1])
                {
                    ex += 1;
                }

                int ey = y;

                while (ey + 1 < Math.min(height, y1) && rowFree(opaque, done, width, ey + 1, x, ex))
                {
                    ey += 1;
                }

                for (int j = y; j <= ey; j++)
                {
                    for (int i = x; i <= ex; i++)
                    {
                        done[j * width + i] = true;
                    }
                }

                rects.add(new int[] {x, y, ex + 1, ey + 1});
            }
        }

        return rects;
    }

    private static boolean rowFree(boolean[] opaque, boolean[] done, int width, int y, int from, int to)
    {
        for (int x = from; x <= to; x++)
        {
            if (!opaque[y * width + x] || done[y * width + x])
            {
                return false;
            }
        }

        return true;
    }
}

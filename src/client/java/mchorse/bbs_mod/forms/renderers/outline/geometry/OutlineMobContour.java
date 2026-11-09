package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The contour of the outline of a flat part, as segments. The outline of a flat part is its silhouette (the texels that are opaque) grown by the width, and the shape
 * of that, with the square corners of the outline of the flat forms, is the union of the squares of the opaque texels each grown by the width: a set of rectangles, whose
 * boundary is made of horizontal and vertical segments. The boundary is found exactly, on a grid whose lines are the edges of the texels moved by the width in both
 * directions, so a width that is not a whole number of texels is exact too. Pure geometry: no graphics context.
 */
final class OutlineMobContour
{
    private static final float EPSILON = 1.0E-4F;

    private OutlineMobContour()
    {}

    /**
     * @param opaque the texels of the region that are opaque, row by row ({@code width * height})
     * @param growX  the width, in texels along x
     * @param growY  the width, in texels along y
     * @return the segments of the boundary of the grown shape as {@code x0, y0, x1, y1} in texels of the region (x to the right, y down), four floats each
     */
    static float[] boundary(boolean[] opaque, int width, int height, float growX, float growY)
    {
        if (width <= 0 || height <= 0)
        {
            return new float[0];
        }

        float[] lines = breakpoints(width, growX);
        float[] rows = breakpoints(height, growY);
        int columns = lines.length - 1;
        int count = rows.length - 1;
        int[][] sum = new int[width + 1][height + 1];

        for (int x = 0; x < width; x++)
        {
            for (int y = 0; y < height; y++)
            {
                sum[x + 1][y + 1] = sum[x][y + 1] + sum[x + 1][y] - sum[x][y] + (opaque[y * width + x] ? 1 : 0);
            }
        }

        boolean[][] occupied = new boolean[columns][count];

        for (int k = 0; k < columns; k++)
        {
            float cx = (lines[k] + lines[k + 1]) / 2F;
            int x0 = Math.max(0, (int) Math.ceil(cx - 1F - growX - EPSILON));
            int x1 = Math.min(width - 1, (int) Math.floor(cx + growX + EPSILON));

            for (int m = 0; m < count; m++)
            {
                float cy = (rows[m] + rows[m + 1]) / 2F;
                int y0 = Math.max(0, (int) Math.ceil(cy - 1F - growY - EPSILON));
                int y1 = Math.min(height - 1, (int) Math.floor(cy + growY + EPSILON));

                /* A texel covers the center of the cell when the cell is inside the texel grown by the width */
                occupied[k][m] = x0 <= x1 && y0 <= y1 && sum[x1 + 1][y1 + 1] - sum[x0][y1 + 1] - sum[x1 + 1][y0] + sum[x0][y0] > 0;
            }
        }

        List<Float> segments = new ArrayList<>();

        /* A vertical segment between two cells next to each other, and the ones on the outer side of the grid; the same for the horizontal ones */
        for (int k = -1; k < columns; k++)
        {
            for (int m = 0; m < count; m++)
            {
                if (k < 0 ? occupied[0][m] : k == columns - 1 ? occupied[k][m] : occupied[k][m] != occupied[k + 1][m])
                {
                    add(segments, lines[k + 1], rows[m], lines[k + 1], rows[m + 1]);
                }
            }
        }

        for (int m = -1; m < count; m++)
        {
            for (int k = 0; k < columns; k++)
            {
                if (m < 0 ? occupied[k][0] : m == count - 1 ? occupied[k][m] : occupied[k][m] != occupied[k][m + 1])
                {
                    add(segments, lines[k], rows[m + 1], lines[k + 1], rows[m + 1]);
                }
            }
        }

        float[] result = new float[segments.size()];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = segments.get(i);
        }

        return result;
    }

    private static void add(List<Float> segments, float x0, float y0, float x1, float y1)
    {
        segments.add(x0);
        segments.add(y0);
        segments.add(x1);
        segments.add(y1);
    }

    /** The lines of the grid along one axis: the edges of the texels, each moved by the width both ways, in order and with the ones that coincide made one. */
    private static float[] breakpoints(int size, float grow)
    {
        float[] all = new float[(size + 1) * 2];

        for (int i = 0; i <= size; i++)
        {
            all[i * 2] = i - grow;
            all[i * 2 + 1] = i + grow;
        }

        Arrays.sort(all);

        float[] kept = new float[all.length];
        int count = 0;

        for (float value : all)
        {
            if (count == 0 || value - kept[count - 1] > EPSILON)
            {
                kept[count++] = value;
            }
        }

        return Arrays.copyOf(kept, count);
    }
}

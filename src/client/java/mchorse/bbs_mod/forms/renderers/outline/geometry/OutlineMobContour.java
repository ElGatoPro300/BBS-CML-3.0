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
     * @return the segments of the boundary of the grown shape as {@code x0, y0, x1, y1} in texels of the region (x to the right, y down), four floats each, each one running so that its
     *         normal {@code (y1 - y0, x0 - x1)} points out of the shape
     */
    static float[] boundary(boolean[] opaque, int width, int height, float growX, float growY)
    {
        return boundary(opaque, width, height, growX, growY, false);
    }

    /**
     * @param outward whether each segment runs so that its normal {@code (y1 - y0, x0 - x1)} points out of the shape (the walls of a flat form and of a label take their side and their light
     *                from it); off, the segments go down and to the right, as they always did (the flat parts of a mob)
     */
    static float[] boundary(boolean[] opaque, int width, int height, float growX, float growY, boolean outward)
    {
        if (width <= 0 || height <= 0)
        {
            return new float[0];
        }

        Grid grid = grid(opaque, width, height, growX, growY, false);
        float[] lines = grid.lines;
        float[] rows = grid.rows;
        boolean[][] occupied = grid.occupied;
        int columns = lines.length - 1;
        int count = rows.length - 1;
        List<Float> segments = new ArrayList<>();

        /* A vertical segment between two cells next to each other, and the ones on the outer side of the grid; the same for the horizontal ones */
        for (int k = -1; k < columns; k++)
        {
            for (int m = 0; m < count; m++)
            {
                if (k < 0 ? occupied[0][m] : k == columns - 1 ? occupied[k][m] : occupied[k][m] != occupied[k + 1][m])
                {
                    /* The segment goes down when the shape is on its left (the outside is to the right) and up when it is on its right, so the normal of the wall (see OutlineMobWalls) points outward */
                    if (!outward || k >= 0 && occupied[k][m])
                    {
                        add(segments, lines[k + 1], rows[m], lines[k + 1], rows[m + 1]);
                    }
                    else
                    {
                        add(segments, lines[k + 1], rows[m + 1], lines[k + 1], rows[m]);
                    }
                }
            }
        }

        for (int m = -1; m < count; m++)
        {
            for (int k = 0; k < columns; k++)
            {
                if (m < 0 ? occupied[k][0] : m == count - 1 ? occupied[k][m] : occupied[k][m] != occupied[k][m + 1])
                {
                    /* To the left when the shape is above the segment (the outside is below) and to the right when it is below */
                    if (outward && m >= 0 && occupied[k][m])
                    {
                        add(segments, lines[k + 1], rows[m + 1], lines[k], rows[m + 1]);
                    }
                    else
                    {
                        add(segments, lines[k], rows[m + 1], lines[k + 1], rows[m + 1]);
                    }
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

    /**
     * The area of the grown shape as rectangles, which is the sheet of the outline: each run of occupied cells of a row of the grid, the rows that repeat joined. With
     * {@code hollow} the cells inside a texel that is opaque are left out (a form that is translucent shows only the ring).
     *
     * @return {@code x0, y0, x1, y1} in texels of the region, four floats each
     */
    static float[] rects(boolean[] opaque, int width, int height, float growX, float growY, boolean hollow)
    {
        if (width <= 0 || height <= 0)
        {
            return new float[0];
        }

        Grid grid = grid(opaque, width, height, growX, growY, hollow);
        int columns = grid.lines.length - 1;
        int count = grid.rows.length - 1;
        boolean[][] fill = new boolean[columns][count];

        for (int k = 0; k < columns; k++)
        {
            for (int m = 0; m < count; m++)
            {
                int tx = (int) Math.floor((grid.lines[k] + grid.lines[k + 1]) / 2F);
                int ty = (int) Math.floor((grid.rows[m] + grid.rows[m + 1]) / 2F);
                boolean inside = tx >= 0 && tx < width && ty >= 0 && ty < height && opaque[ty * width + tx];

                fill[k][m] = grid.occupied[k][m] && !(hollow && inside);
            }
        }

        List<Float> rects = new ArrayList<>();
        /* The rectangles still open: the run [k0, k1] that started at the row where it did */
        int[][] open = new int[columns][];

        for (int m = 0; m <= count; m++)
        {
            int k = 0;

            while (k < columns)
            {
                if (m < count && fill[k][m])
                {
                    int end = k;

                    while (end + 1 < columns && fill[end + 1][m])
                    {
                        end += 1;
                    }

                    /* A rectangle that was open inside this run (the row above had a shorter run there) ends here */
                    for (int j = k + 1; j <= end; j++)
                    {
                        close(rects, grid, open, j, m);
                    }

                    /* The same run as the row above continues its rectangle */
                    if (open[k] != null && open[k][1] == end)
                    {
                        k = end + 1;

                        continue;
                    }

                    close(rects, grid, open, k, m);
                    open[k] = new int[] {m, end};
                    k = end + 1;
                }
                else
                {
                    close(rects, grid, open, k, m);
                    k += 1;
                }
            }
        }

        float[] result = new float[rects.size()];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = rects.get(i);
        }

        return result;
    }

    /** Ends the rectangle that started at column {@code k}, whose last row is the one before {@code row}. */
    private static void close(List<Float> rects, Grid grid, int[][] open, int k, int row)
    {
        if (open[k] == null)
        {
            return;
        }

        add(rects, grid.lines[k], grid.rows[open[k][0]], grid.lines[open[k][1] + 1], grid.rows[row]);
        open[k] = null;
    }

    /** The grid of the grown shape: its lines along each axis and which cells a texel grown covers. */
    private static final class Grid
    {
        float[] lines;
        float[] rows;
        boolean[][] occupied;
    }

    /** @param edges whether the edges of the texels themselves are lines of the grid too (the cells then are each inside a texel or outside every one) */
    private static Grid grid(boolean[] opaque, int width, int height, float growX, float growY, boolean edges)
    {
        Grid grid = new Grid();
        float[] lines = breakpoints(width, growX, edges);
        float[] rows = breakpoints(height, growY, edges);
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

        grid.lines = lines;
        grid.rows = rows;
        grid.occupied = occupied;

        return grid;
    }

    private static void add(List<Float> segments, float x0, float y0, float x1, float y1)
    {
        segments.add(x0);
        segments.add(y0);
        segments.add(x1);
        segments.add(y1);
    }

    /** The lines of the grid along one axis: the edges of the texels, each moved by the width both ways, in order and with the ones that coincide made one. */
    private static float[] breakpoints(int size, float grow, boolean edges)
    {
        int each = edges ? 3 : 2;
        float[] all = new float[(size + 1) * each];

        for (int i = 0; i <= size; i++)
        {
            all[i * each] = i - grow;
            all[i * each + 1] = i + grow;

            if (edges)
            {
                all[i * each + 2] = i;
            }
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

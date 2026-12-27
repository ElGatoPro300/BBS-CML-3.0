package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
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

    /** The opaque texels of a region of an image, ready to be grown. It is worth keeping: a form that is stretched asks for the same one with another width in many frames. */
    static final class Region
    {
        private final int width;
        private final int height;
        /** The texels of each row, and the ones 2, 4, 8... rows from each one on have together; the same by columns. */
        private final List<BitSet[]> rows = new ArrayList<>();
        private final List<BitSet[]> columns = new ArrayList<>();

        /** @param opaque the texels that are, row by row ({@code width * height}) */
        Region(boolean[] opaque, int width, int height)
        {
            BitSet[] rows = lines(height, width);
            BitSet[] columns = lines(width, height);

            for (int y = 0; y < height; y++)
            {
                for (int x = 0; x < width; x++)
                {
                    if (opaque[y * width + x])
                    {
                        rows[y].set(x);
                        columns[x].set(y);
                    }
                }
            }

            this.width = width;
            this.height = height;
            this.rows.add(rows);
            this.columns.add(columns);
        }

        private static BitSet[] lines(int count, int size)
        {
            BitSet[] lines = new BitSet[count];

            for (int i = 0; i < count; i++)
            {
                lines[i] = new BitSet(size);
            }

            return lines;
        }
    }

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
        return width <= 0 || height <= 0 ? new float[0] : boundary(new Region(opaque, width, height), growX, growY);
    }

    static float[] boundary(Region region, float growX, float growY)
    {
        Axis across = new Axis(region.width, growX, false);
        Axis down = new Axis(region.height, growY, false);
        float[] lines = across.lines;
        float[] rows = down.lines;
        List<Float> segments = new ArrayList<>();

        /* A vertical segment between two cells next to each other, and the ones on the outer side of the grid; the same for the horizontal ones */
        BitSet[] occupied = occupied(region.columns, down, across);

        for (int k = -1; k < across.cells; k++)
        {
            BitSet between = between(occupied, k);

            for (int m = between.nextSetBit(0); m >= 0; m = between.nextSetBit(m + 1))
            {
                /* The segment goes down when the shape is on its left (the outside is to the right) and up when it is on its right, so the normal of the wall (see OutlineMobWalls) points outward */
                if (k >= 0 && occupied[k].get(m))
                {
                    add(segments, lines[k + 1], rows[m], lines[k + 1], rows[m + 1]);
                }
                else
                {
                    add(segments, lines[k + 1], rows[m + 1], lines[k + 1], rows[m]);
                }
            }
        }

        occupied = occupied(region.rows, across, down);

        for (int m = -1; m < down.cells; m++)
        {
            BitSet between = between(occupied, m);

            for (int k = between.nextSetBit(0); k >= 0; k = between.nextSetBit(k + 1))
            {
                /* To the left when the shape is above the segment (the outside is below) and to the right when it is below */
                if (m >= 0 && occupied[m].get(k))
                {
                    add(segments, lines[k + 1], rows[m + 1], lines[k], rows[m + 1]);
                }
                else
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

    /**
     * The area of the grown shape as rectangles, which is the sheet of the outline: each run of occupied cells of a row of the grid, the rows that repeat joined. With
     * {@code hollow} the cells inside a texel that is opaque are left out (a form that is translucent shows only the ring).
     *
     * @return {@code x0, y0, x1, y1} in texels of the region, four floats each
     */
    static float[] rects(boolean[] opaque, int width, int height, float growX, float growY, boolean hollow)
    {
        return width <= 0 || height <= 0 ? new float[0] : rects(new Region(opaque, width, height), growX, growY, hollow);
    }

    static float[] rects(Region region, float growX, float growY, boolean hollow)
    {
        Axis across = new Axis(region.width, growX, hollow);
        Axis down = new Axis(region.height, growY, hollow);
        BitSet[] occupied = occupied(region.rows, across, down);
        List<Float> rects = new ArrayList<>();
        /* The rectangles still open, from the left to the right: the column each one starts at, the one it ends at and the row it started at */
        List<int[]> open = new ArrayList<>();

        for (int m = 0; m <= down.cells; m++)
        {
            BitSet fill = m < down.cells ? (BitSet) occupied[m].clone() : new BitSet();

            if (hollow && m < down.cells && down.texel[m] >= 0 && down.texel[m] < region.height)
            {
                across.clearInside(region.rows.get(0)[down.texel[m]], fill);
            }

            List<int[]> now = new ArrayList<>();
            int at = 0;

            for (int k = fill.nextSetBit(0); k >= 0; k = fill.nextSetBit(now.get(now.size() - 1)[1] + 1))
            {
                int end = fill.nextClearBit(k) - 1;

                /* The ones that started where there is nothing now */
                for (; at < open.size() && open.get(at)[0] < k; at++)
                {
                    close(rects, across, down, open.get(at), m);
                }

                int[] same = at < open.size() && open.get(at)[0] == k ? open.get(at++) : null;

                /* A rectangle that was open inside this run (the row above had a shorter run there) ends here */
                for (; at < open.size() && open.get(at)[0] <= end; at++)
                {
                    close(rects, across, down, open.get(at), m);
                }

                /* The same run as the row above continues its rectangle */
                if (same != null && same[1] != end)
                {
                    close(rects, across, down, same, m);
                    same = null;
                }

                now.add(same == null ? new int[] {k, end, m} : same);
            }

            for (; at < open.size(); at++)
            {
                close(rects, across, down, open.get(at), m);
            }

            open = now;
        }

        float[] result = new float[rects.size()];

        for (int i = 0; i < result.length; i++)
        {
            result[i] = rects.get(i);
        }

        return result;
    }

    /** Ends a rectangle, whose last row is the one before {@code row}. */
    private static void close(List<Float> rects, Axis across, Axis down, int[] open, int row)
    {
        add(rects, across.lines[open[0]], down.lines[open[2]], across.lines[open[1] + 1], down.lines[row]);
    }

    /** The grid of the grown shape along one axis: its lines, and the texels that cover each cell once they are grown. */
    private static final class Axis
    {
        final float[] lines;
        final int cells;
        /** The first and the last texel that reach each cell; none does when the last one is before the first. */
        private final int[] first;
        private final int[] last;
        /** The texel the middle of each cell is in, which can be out of the region. */
        private final int[] texel;

        /** @param edges whether the edges of the texels themselves are lines of the grid too (the cells then are each inside a texel or outside every one) */
        private Axis(int size, float grow, boolean edges)
        {
            this.lines = breakpoints(size, grow, edges);
            this.cells = this.lines.length - 1;
            this.first = new int[this.cells];
            this.last = new int[this.cells];
            this.texel = new int[this.cells];

            for (int i = 0; i < this.cells; i++)
            {
                float middle = (this.lines[i] + this.lines[i + 1]) / 2F;

                /* A texel covers the center of the cell when the cell is inside the texel grown by the width */
                this.first[i] = Math.max(0, (int) Math.ceil(middle - 1F - grow - EPSILON));
                this.last[i] = Math.min(size - 1, (int) Math.floor(middle + grow + EPSILON));
                this.texel[i] = (int) Math.floor(middle);
            }
        }

        /** Marks the cells some of the texels of a line of the region reach. Both ends of what reaches a cell only go up from one cell to the next. */
        private void cover(BitSet texels, BitSet cells)
        {
            int cell = 0;

            for (int from = texels.nextSetBit(0); from >= 0; )
            {
                int to = texels.nextClearBit(from) - 1;

                while (cell < this.cells && this.last[cell] < from)
                {
                    cell += 1;
                }

                int start = cell;

                while (cell < this.cells && this.first[cell] <= to)
                {
                    cell += 1;
                }

                cells.set(start, cell);
                from = texels.nextSetBit(to + 1);
            }
        }

        /** Takes out the cells that are inside of the texels of a line of the region. */
        private void clearInside(BitSet texels, BitSet cells)
        {
            for (int cell = 0; cell < this.cells; cell++)
            {
                if (this.texel[cell] >= 0 && texels.get(this.texel[cell]))
                {
                    cells.clear(cell);
                }
            }
        }
    }

    /**
     * Which cells of the grid some grown texel covers. A line of cells has the ones all the texels that reach it have together, so they are put together by powers of two and each line takes
     * two of those, whatever the width is.
     *
     * @param together the texels of the lines of the region, by powers of two; what is missing is added
     * @param along  the axis the lines go along
     * @param across the axis they are one after another in
     * @return the cells of each line of the grid
     */
    private static BitSet[] occupied(List<BitSet[]> together, Axis along, Axis across)
    {
        BitSet[] occupied = new BitSet[across.cells];

        for (int line = 0; line < occupied.length; line++)
        {
            int first = across.first[line];
            int last = across.last[line];

            if (line > 0 && first == across.first[line - 1] && last == across.last[line - 1])
            {
                occupied[line] = occupied[line - 1];

                continue;
            }

            occupied[line] = new BitSet(along.cells);

            if (first > last)
            {
                continue;
            }

            int power = 31 - Integer.numberOfLeadingZeros(last - first + 1);

            while (together.size() <= power)
            {
                together.add(pairs(together.get(together.size() - 1), 1 << together.size() - 1));
            }

            BitSet all = (BitSet) together.get(power)[first].clone();

            all.or(together.get(power)[last + 1 - (1 << power)]);
            along.cover(all, occupied[line]);
        }

        return occupied;
    }

    /** @return each line with the one that is some lines after it; the last ones have none */
    private static BitSet[] pairs(BitSet[] lines, int apart)
    {
        BitSet[] pairs = new BitSet[Math.max(0, lines.length - apart)];

        for (int i = 0; i < pairs.length; i++)
        {
            pairs[i] = (BitSet) lines[i].clone();
            pairs[i].or(lines[i + apart]);
        }

        return pairs;
    }

    /** @return the cells only one of two lines has: where the shape starts or ends between them */
    private static BitSet between(BitSet[] occupied, int line)
    {
        BitSet between = line < 0 ? new BitSet() : (BitSet) occupied[line].clone();

        if (line + 1 < occupied.length)
        {
            between.xor(occupied[line + 1]);
        }

        return between;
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

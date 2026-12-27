package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * What a dissolve leaves out of a flat form, as a grid with only the lines where something changes: two rows or two columns that are alike are one. Zero-UI.
 *
 * @param xs   where its lines are on the plane, from the lowest to the highest
 * @param kept whether each cell is drawn, row by row
 */
public record SheetHoles(float[] xs, float[] ys, boolean[] kept)
{
    /** Keeps the last ones of a form: the pattern is stuck to it, or to what it is stuck to, and is the same in all the poses. */
    public static final class Known
    {
        private static final int MOST = 128;

        private final Map<GeometryKey, SheetHoles> known = new LinkedHashMap<>(MOST, 0.75F, true)
        {
            @Override
            protected boolean removeEldestEntry(Map.Entry<GeometryKey, SheetHoles> eldest)
            {
                return this.size() > MOST;
            }
        };

        /** Render thread only. */
        SheetHoles get(GeometryKey key, Supplier<SheetHoles> made)
        {
            SheetHoles holes = this.known.get(key);

            if (holes == null)
            {
                holes = made.get();
                this.known.put(key, holes);
            }

            return holes;
        }
    }

    static SheetHoles of(float[] xs, float[] ys, boolean[] kept)
    {
        int columns = xs.length - 1;
        int rows = ys.length - 1;
        int[] column = new int[columns];
        int[] row = new int[rows];
        int across = 0;
        int down = 0;

        for (int i = 0; i < columns; i++)
        {
            if (i == 0 || !isColumnAlike(kept, columns, rows, i))
            {
                column[across] = i;
                across += 1;
            }
        }

        for (int i = 0; i < rows; i++)
        {
            if (i == 0 || !Arrays.equals(kept, i * columns, (i + 1) * columns, kept, (i - 1) * columns, i * columns))
            {
                row[down] = i;
                down += 1;
            }
        }

        float[] linesX = new float[across + 1];
        float[] linesY = new float[down + 1];
        boolean[] left = new boolean[across * down];

        for (int i = 0; i < across; i++)
        {
            linesX[i] = xs[column[i]];
        }

        for (int i = 0; i < down; i++)
        {
            linesY[i] = ys[row[i]];
        }

        for (int i = 0; i < left.length; i++)
        {
            left[i] = kept[row[i / across] * columns + column[i % across]];
        }

        linesX[across] = xs[columns];
        linesY[down] = ys[rows];

        return new SheetHoles(linesX, linesY, left);
    }

    private static boolean isColumnAlike(boolean[] kept, int columns, int rows, int column)
    {
        for (int row = 0; row < rows; row++)
        {
            if (kept[row * columns + column] != kept[row * columns + column - 1])
            {
                return false;
            }
        }

        return true;
    }
}

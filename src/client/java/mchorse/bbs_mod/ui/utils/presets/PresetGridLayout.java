package mchorse.bbs_mod.ui.utils.presets;

/** Page geometry of the presets grid: how many cells a cell size has and how big each one is. */
public final class PresetGridLayout
{
    public static final int SIZE_VERY_LARGE = 0;
    public static final int SIZE_LARGE = 1;
    public static final int SIZE_MEDIUM = 2;
    public static final int SIZE_SMALL = 3;
    public static final int MAX_CELLS = 36;

    private static final int PADDING = 6;
    private static final int SPACING = 4;

    private PresetGridLayout()
    {}

    public static int clampSize(int size)
    {
        return Math.max(SIZE_VERY_LARGE, Math.min(SIZE_SMALL, size));
    }

    /** The grid is square: columns and rows are the same number. */
    public static int getColumns(int size)
    {
        return switch (clampSize(size))
        {
            case SIZE_VERY_LARGE -> 3;
            case SIZE_MEDIUM -> 5;
            case SIZE_SMALL -> 6;
            default -> 4;
        };
    }

    public static int getPageSize(int size)
    {
        int columns = getColumns(size);

        return columns * columns;
    }

    /** Returns x, y, width and height of the cell, relative to the area the grid fills, under the top row of controls. */
    public static int[] getCellBounds(int index, int size, int areaW, int areaH, int top)
    {
        int columns = getColumns(size);
        int availableW = Math.max(1, areaW - PADDING * 2);
        int availableH = Math.max(1, areaH - top - PADDING);
        int cellW = Math.max(1, (availableW - (columns - 1) * SPACING) / columns);
        int stretchedH = Math.max(1, (availableH - (columns - 1) * SPACING) / columns);
        int cellH = Math.min(stretchedH, cellW);

        return new int[] {PADDING + index % columns * (cellW + SPACING), top + index / columns * (cellH + SPACING), cellW, cellH};
    }
}

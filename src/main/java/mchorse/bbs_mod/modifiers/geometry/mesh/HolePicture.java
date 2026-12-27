package mchorse.bbs_mod.modifiers.geometry.mesh;

/**
 * In which order a dissolve leaves out the blocks of many quads ({@link HoleOrder}), as a picture: each quad has a tile of its own, with a texel for each of its blocks. With it the quads do not
 * have to be cut into their blocks, and it is the same one for any number of blocks that are gone. Around each tile there is a border that goes on as its edge does, for what falls right on it.
 * Zero-UI.
 */
public final class HolePicture
{
    /** The parts of a texel a spot is told in: as many as an edge can be cut into, so the points of a cut are right on them. */
    public static final int PARTS = GeometryMesh.MAX_PARTS;
    /** Texels along a side: the spots are numbers of 16 bits with a sign. */
    private static final int MOST = Short.MAX_VALUE / PARTS;
    private static final int BORDER = 1;
    /** Blocks along a side of a quad that is two triangles: theirs do not go along its sides, so it is looked at more finely. */
    private static final int LOOSE = GeometryMesh.MAX_PARTS * 4;
    /** The order of a block that is never gone. The rest are under it. */
    private static final int KEPT = 0xFFFF;

    private final int width;
    private final int height;
    private final short[] texels;
    /** For each quad, where its tile is, without the border, and how many blocks it has: four numbers. */
    private final int[] tiles;

    /**
     * @param cells  the first cell of each quad, and the end of the last one
     * @param orders the one of the block each cell is of
     * @return {@code null} when there are too many quads for a picture
     */
    static HolePicture of(CutMesh cut, int[] cells, float[] orders)
    {
        int quads = cells.length - 1;
        int[] tiles = new int[quads * 4];
        int widest = 1;
        long area = 0L;

        for (int quad = 0; quad < quads; quad++)
        {
            FaceGrid grid = cells[quad] == cells[quad + 1] ? null : cut.gridOf(cut.faceOf(cells[quad]));

            tiles[quad * 4 + 2] = grid == null ? 1 : grid.isTriangle() ? LOOSE : grid.columns();
            tiles[quad * 4 + 3] = grid == null ? 1 : grid.isTriangle() ? LOOSE : grid.rows();
            widest = Math.max(widest, Math.max(tiles[quad * 4 + 2], tiles[quad * 4 + 3]));
            area += (tiles[quad * 4 + 2] + BORDER * 2L) * (tiles[quad * 4 + 3] + BORDER * 2L);
        }

        int width = place(tiles, Math.max(widest + BORDER * 2, (int) Math.ceil(Math.sqrt(area))));
        int height = 0;

        for (int quad = 0; quad < quads; quad++)
        {
            height = Math.max(height, tiles[quad * 4 + 1] + tiles[quad * 4 + 3] + BORDER);
        }

        return width > MOST || height > MOST ? null : new HolePicture(cut, cells, orders, tiles, width, Math.max(1, height));
    }

    /**
     * Gives each tile its place, row after row from the tallest one to the lowest, so a few big ones do not make room around the small ones.
     *
     * @return the width of the picture
     */
    private static int place(int[] tiles, int width)
    {
        int[] tall = new int[LOOSE + 1];
        int left = 0;
        int top = 0;
        int row = 0;

        for (int quad = 0; quad < tiles.length / 4; quad++)
        {
            tall[tiles[quad * 4 + 3]] += 1;
        }

        int[] order = new int[tiles.length / 4];

        for (int i = LOOSE, at = 0; i >= 0; i--)
        {
            int count = tall[i];

            tall[i] = at;
            at += count;
        }

        for (int quad = 0; quad < order.length; quad++)
        {
            order[tall[tiles[quad * 4 + 3]]++] = quad;
        }

        for (int quad : order)
        {
            int across = tiles[quad * 4 + 2] + BORDER * 2;

            if (left + across > width)
            {
                left = 0;
                top += row;
                row = 0;
            }

            tiles[quad * 4] = left + BORDER;
            tiles[quad * 4 + 1] = top + BORDER;
            left += across;
            row = Math.max(row, tiles[quad * 4 + 3] + BORDER * 2);
        }

        return width;
    }

    private HolePicture(CutMesh cut, int[] cells, float[] orders, int[] tiles, int width, int height)
    {
        this.width = width;
        this.height = height;
        this.texels = new short[width * height];
        this.tiles = tiles;

        for (int quad = 0; quad < cells.length - 1; quad++)
        {
            int left = tiles[quad * 4];
            int top = tiles[quad * 4 + 1];
            int across = tiles[quad * 4 + 2];
            int down = tiles[quad * 4 + 3];

            for (int y = -BORDER; y < down + BORDER; y++)
            {
                for (int x = -BORDER; x < across + BORDER; x++)
                {
                    float s = (Math.max(0, Math.min(across - 1, x)) + 0.5F) / across;
                    float t = (Math.max(0, Math.min(down - 1, y)) + 0.5F) / down;

                    this.texels[(top + y) * width + left + x] = (short) (int) (orderAt(cut, cells[quad], cells[quad + 1], orders, s, t) * KEPT);
                }
            }
        }
    }

    /**
     * @param s from the side the first corner of the quad is on to the one of the second, 0 to 1
     * @param t from the side of the first two corners to the one of the other two
     */
    private static float orderAt(CutMesh cut, int first, int end, float[] orders, float s, float t)
    {
        if (first == end)
        {
            return 1F;
        }

        int face = cut.faceOf(first);
        FaceGrid grid = cut.gridOf(face);
        float down = t;
        float along = s;

        if (grid.isTriangle())
        {
            /* The first one has the corners 0, 1 and 2 of the quad, and the other one 0, 2 and 3 */
            boolean second = t > s;

            for (int cell = first; second && cell < end && cut.faceOf(cell) == face; cell++)
            {
                first = cell + 1;
            }

            if (first == end)
            {
                return 1F;
            }

            float[] mix = second ? new float[] {1F - t, s, t - s} : new float[] {1F - s, s - t, t};

            grid = cut.gridOf(cut.faceOf(first));
            down = 1F - mix[grid.corners()[0]];
            along = down > 0F ? mix[grid.corners()[2]] / down : 0F;
        }

        int row = Math.min(grid.rows() - 1, (int) (down * grid.rows()));
        int column = Math.min(grid.columns() - 1, (int) (along * grid.columns()));

        return Math.min(1F, orders[first + row * grid.columns() + column]);
    }

    public int width()
    {
        return this.width;
    }

    public int height()
    {
        return this.height;
    }

    /** The order of each texel, row by row, in 16 bits with no sign: from 0 for the first that goes to all of them for one that stays. */
    public short[] texels()
    {
        return this.texels;
    }

    /**
     * @param s as in the tile, 0 to 1 from the first corner of the quad to the second one
     * @param t the same from the second one to the third
     * @return the place on the picture in {@link #PARTS} of a texel: the column in the lower 16 bits and the row in the higher ones
     */
    public int spot(int quad, float s, float t)
    {
        int column = Math.round((this.tiles[quad * 4] + clamp(s) * this.tiles[quad * 4 + 2]) * PARTS);
        int row = Math.round((this.tiles[quad * 4 + 1] + clamp(t) * this.tiles[quad * 4 + 3]) * PARTS);

        return column | row << 16;
    }

    private static float clamp(float part)
    {
        return Math.max(0F, Math.min(1F, part));
    }
}

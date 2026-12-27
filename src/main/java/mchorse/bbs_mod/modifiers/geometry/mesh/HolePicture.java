package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

import java.util.Arrays;
import java.util.function.IntFunction;

/**
 * In which order a dissolve leaves out the blocks of many faces ({@link HoleOrder}), as a picture: each face has a tile of its own, with a texel for each of its blocks. With it the faces do not
 * have to be cut into their blocks, and it is the same one for any number of blocks that are gone ({@link HoleAmounts}). Around each tile there is a border that goes on as its edge does, for what
 * falls right on it. Zero-UI.
 */
public final class HolePicture
{
    /** The parts of a texel a spot is told in: as many as an edge can be cut into, so the points of a cut are right on them. */
    public static final int PARTS = GeometryMesh.MAX_PARTS;
    /** Texels along a side: the spots are numbers of 16 bits with a sign. */
    private static final int MOST = Short.MAX_VALUE / PARTS;
    private static final int BORDER = 1;
    /** The most blocks along a side of a tile. */
    static final int MOST_ACROSS = MOST - BORDER * 2;
    /** The groups a vertex can be of when the ones of a draw do not have as many blocks gone: as many as fit in the bits its spot leaves free, two in each half. */
    public static final int MOST_GROUPS = 16;
    /** The first of them. */
    public static final int GROUP_BIT = 14;
    /** The first rows of a picture with groups have nothing: a real overlay, or a real light, would be there. */
    public static final int SOLID = 16;
    /** Texels along a side of one with groups. */
    private static final int MOST_GROUPED = 1 << GROUP_BIT - 4;
    /** How many times more texels than blocks there are along a side of a triangle: the blocks do not go along the sides of its tile, so it is looked at more finely. */
    private static final int LOOSE = 8;
    private static final int MOST_LOOSE = GeometryMesh.MAX_PARTS * 4;
    /** The order of a block that is never gone. The rest are under it. */
    private static final int KEPT = 0xFFFF;

    private final int width;
    private final int height;
    /** The numbers of a texel: the order alone, or also where its block is in the box, along its three axes. */
    private final int channels;
    private final short[] texels;
    private final HoleBox box;
    /** For each face, where its tile is, without the border, and how many blocks it has: four numbers. */
    private final int[] tiles;
    /** The block of each texel, or -1, to write another one with the same tiles; {@code null} when nobody is going to. */
    private final int[] blocks;
    /** The most blocks there are along an edge of a mesh. */
    private int most = GeometryMesh.MAX_PARTS;
    /** What the tiles of the faces of a mesh go by, or {@code null}. */
    private Layout layout;

    /** @param along the blocks along each edge */
    private record Layout(CutMesh cut, int quads, int[] along)
    {
        private boolean isOf(CutMesh cut, int quads, int[] along)
        {
            return this.cut == cut && this.quads == quads && Arrays.equals(this.along, along);
        }
    }

    /**
     * The blocks of the faces, as each cell of them needs it.
     *
     * @param singles the blocks that are a face by themselves, after the other ones
     * @param kept    whether the block of each texel is remembered
     */
    private record Cells(CutMesh cut, int[] first, int[] blocks, float[] orders, Vector3f[] places, HoleBox box, int[] singles, boolean grouped, boolean kept)
    {}

    /**
     * @param mesh  the faces with the joint of their bone straight
     * @param quads how many quads the faces were made of, for a tile for each one; 0 for one for each face
     * @param box   the one the places of the blocks are told in, always; {@code null} for the one around them, and only when they have to be known
     * @param shell where the faces are around their bone, whose blocks they go by, or {@code null} when they are its own
     * @param most  the most blocks along an edge
     * @return {@code null} when there are too many faces for a picture
     */
    static HolePicture of(GeometryMesh mesh, HoleOrder order, int quads, HoleBox box, ShellSpace shell, int most)
    {
        return fitting(mesh, order, quads, box, shell, null, false, most);
    }

    /**
     * The same with a tile for each face, for a mesh that has them again and again: usually only the order is not the same, and the tiles are.
     *
     * @param last another one of the same mesh, or {@code null}
     */
    static HolePicture again(GeometryMesh mesh, HoleOrder order, ShellSpace shell, HolePicture last)
    {
        return fitting(mesh, order, 0, null, shell, last, true, GeometryMesh.MAX_PARTS);
    }

    /** @param kept whether another one is going to be made from it, which takes some memory */
    private static HolePicture fitting(GeometryMesh mesh, HoleOrder order, int quads, HoleBox box, ShellSpace shell, HolePicture last, boolean kept, int limit)
    {
        HolePicture picture = null;

        /* Bigger blocks, until all of them fit */
        for (int most = Math.min(limit, mesh.mostParts()); most > 0 && picture == null; most /= 2)
        {
            picture = of(mesh, order, quads, box, shell, last, kept, most);

            if (picture != null)
            {
                picture.most = most;
            }
        }

        return picture;
    }

    /** @param most the most blocks along an edge */
    private static HolePicture of(GeometryMesh mesh, HoleOrder order, int quads, HoleBox box, ShellSpace shell, HolePicture last, boolean kept, int most)
    {
        int[] along = HoleOrder.along(mesh, order, shell, most);
        CutRest rest = mesh.cut(Arrays.stream(along).map((each) -> GeometryDriver.partsOf(1, each, most)).toArray(), false);
        CutBlocks blocks = shell == null ? rest.blocks(along) : CutBlocks.of(mesh, rest.cut(), along, shell);
        float[] orders = new float[blocks.all().size()];
        Vector3f[] places = box != null || order.isPlaced() ? new Vector3f[orders.length] : null;

        for (int i = 0; i < orders.length; i++)
        {
            orders[i] = Math.min(1F, order.of(blocks.all().get(i)));

            if (places != null)
            {
                places[i] = order.placeOf(blocks.all().get(i), new Vector3f());
            }
        }

        HoleBox around = box == null ? HoleBox.around(places) : box;

        if (last != null && last.layout != null && last.layout.isOf(rest.cut(), quads, along))
        {
            HolePicture picture = last.with(orders, places, around);

            picture.layout = last.layout;

            return picture;
        }

        HolePicture picture = of(new Cells(rest.cut(), quads > 0 ? rest.quads(quads) : rest.cut().faceStarts(), blocks.ofCell(), orders, places, around, new int[0], false, kept));

        if (picture != null && kept)
        {
            picture.layout = new Layout(rest.cut(), quads, along);
        }

        return picture;
    }

    /**
     * @param cut     the faces cut into their blocks, or {@code null} for none
     * @param first   the first cell of each face, and the end of the last one. The two triangles of one that is not flat go together
     * @param blocks  the one of each cell
     * @param singles the ones that are a face by themselves: their tiles go after the ones of the faces
     * @param orders  of each block, up to 1
     * @param parts   where each one is in the box of its group, 0 to 1 along each axis, or {@code null} when that does not matter
     * @return a picture whose spots leave room for the {@link #groupBits}, or {@code null} when there are too many
     */
    static HolePicture ofGroups(CutMesh cut, int[] first, int[] blocks, int[] singles, float[] orders, Vector3f[] parts)
    {
        return of(new Cells(cut, first, blocks, orders, parts, new HoleBox(new Vector3f(), new Vector3f(1F)), singles, true, true));
    }

    /** What is added to a spot for a vertex to be of a group. */
    public static int groupBits(int group)
    {
        return (group & 3) << GROUP_BIT | (group >> 2 & 3) << GROUP_BIT + 16;
    }

    private static int loose(FaceGrid grid)
    {
        return Math.min(MOST_LOOSE, Math.max(grid.rows(), grid.columns()) * LOOSE);
    }

    private static HolePicture of(Cells all)
    {
        CutMesh cut = all.cut();
        int[] cells = all.first();
        int quads = cells.length - 1;
        int[] tiles = new int[(quads + all.singles().length) * 4];
        int widest = 1;
        long area = 0L;

        for (int quad = 0; quad < quads; quad++)
        {
            FaceGrid grid = cells[quad] == cells[quad + 1] ? null : cut.gridOf(cut.faceOf(cells[quad]));

            tiles[quad * 4 + 2] = grid == null ? 1 : grid.isTriangle() ? loose(grid) : grid.columns();
            tiles[quad * 4 + 3] = grid == null ? 1 : grid.isTriangle() ? loose(grid) : grid.rows();
            widest = Math.max(widest, tiles[quad * 4 + 2]);
            area += (tiles[quad * 4 + 2] + BORDER * 2L) * (tiles[quad * 4 + 3] + BORDER * 2L);
        }

        int width = place(tiles, quads, all.grouped() ? SOLID : 0, Math.max(widest + BORDER * 2, (int) Math.ceil(Math.sqrt(area + all.singles().length))));
        int height = all.grouped() ? SOLID : 0;
        int most = all.grouped() ? MOST_GROUPED : MOST;

        for (int quad = 0; quad < quads; quad++)
        {
            height = Math.max(height, tiles[quad * 4 + 1] + tiles[quad * 4 + 3] + BORDER);
        }

        /* One texel is enough for something that is there or not as one */
        for (int i = 0; i < all.singles().length; i++)
        {
            tiles[(quads + i) * 4] = i % width;
            tiles[(quads + i) * 4 + 1] = height + i / width;
            tiles[(quads + i) * 4 + 2] = 1;
            tiles[(quads + i) * 4 + 3] = 1;
        }

        height += (all.singles().length + width - 1) / width;

        return width > most || height > most ? null : new HolePicture(all, tiles, width, Math.max(1, height));
    }

    /**
     * Gives each tile its place, row after row from the tallest one to the lowest, so a few big ones do not make room around the small ones.
     *
     * @param count how many there are
     * @param top   where the first row starts
     * @return the width of the picture
     */
    private static int place(int[] tiles, int count, int top, int width)
    {
        int[] tall = new int[MOST_LOOSE + 1];
        int left = 0;
        int row = 0;

        for (int quad = 0; quad < count; quad++)
        {
            tall[tiles[quad * 4 + 3]] += 1;
        }

        int[] order = new int[count];

        for (int i = MOST_LOOSE, at = 0; i >= 0; i--)
        {
            int alike = tall[i];

            tall[i] = at;
            at += alike;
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

    /**
     * @param block gives the one of a row and a column
     * @return one with a tile for all of a grid, of up to {@link #MOST_ACROSS} along each side
     */
    static HolePicture ofGrid(int columns, int rows, IntFunction<GeometryBlock> block, HoleOrder order)
    {
        float[] orders = new float[columns * rows];
        Vector3f[] places = order.isPlaced() ? new Vector3f[orders.length] : null;

        for (int i = 0; i < orders.length; i++)
        {
            GeometryBlock each = block.apply(i);

            orders[i] = Math.min(1F, order.of(each));

            if (places != null)
            {
                places[i] = order.placeOf(each, new Vector3f());
            }
        }

        HolePicture picture = new HolePicture(columns + BORDER * 2, rows + BORDER * 2, places != null, HoleBox.around(places), new int[] {BORDER, BORDER, columns, rows}, null);

        for (int i = 0; i < picture.width * picture.height; i++)
        {
            int column = Math.max(0, Math.min(columns - 1, i % picture.width - BORDER));
            int row = Math.max(0, Math.min(rows - 1, i / picture.width - BORDER));

            picture.write(i * picture.channels, orders, places, row * columns + column);
        }

        return picture;
    }

    private HolePicture(int width, int height, boolean placed, HoleBox box, int[] tiles, int[] blocks)
    {
        this.blocks = blocks;
        this.width = width;
        this.height = height;
        this.channels = placed ? 4 : 1;
        this.texels = new short[width * height * this.channels];
        this.tiles = tiles;
        this.box = box;
    }

    private HolePicture(Cells all, int[] tiles, int width, int height)
    {
        this(width, height, all.places() != null, all.box(), tiles, all.kept() ? new int[width * height] : null);

        int[] blocks = all.kept() ? this.blocks : new int[width * height];

        Arrays.fill(blocks, -1);

        for (int face = 0; face < all.first().length - 1; face++)
        {
            int left = tiles[face * 4];
            int top = tiles[face * 4 + 1];
            int across = tiles[face * 4 + 2];
            int down = tiles[face * 4 + 3];

            for (int y = -BORDER; y < down + BORDER; y++)
            {
                for (int x = -BORDER; x < across + BORDER; x++)
                {
                    float s = (Math.max(0, Math.min(across - 1, x)) + 0.5F) / across;
                    float t = (Math.max(0, Math.min(down - 1, y)) + 0.5F) / down;
                    int cell = cellAt(all.cut(), all.first()[face], all.first()[face + 1], s, t);

                    blocks[(top + y) * width + left + x] = cell < 0 ? -1 : all.blocks()[cell];
                }
            }
        }

        for (int i = 0, at = (all.first().length - 1) * 4; i < all.singles().length; i++, at += 4)
        {
            blocks[tiles[at + 1] * width + tiles[at]] = all.singles()[i];
        }

        this.writeAll(blocks, all.orders(), all.places());
    }

    /**
     * @param orders as in {@link #ofGroups}
     * @param parts  the same
     * @return one with groups with the same tiles, for blocks that go in another order
     */
    HolePicture with(float[] orders, Vector3f[] parts)
    {
        return this.with(orders, parts, this.box);
    }

    /**
     * @param amounts how many of its blocks are gone
     * @return the same with that in it, for when there is no other place to tell it: its amounts are {@link HoleAmounts#BAKED}
     */
    public HolePicture baked(HoleAmounts amounts)
    {
        HolePicture picture = new HolePicture(this.width, this.height, this.channels > 1, this.box, this.tiles, null);
        float[] place = new float[3];

        System.arraycopy(this.texels, 0, picture.texels, 0, this.texels.length);

        for (int at = 0; at < this.texels.length; at += this.channels)
        {
            int order = this.texels[at] & 0xFFFF;

            for (int axis = 0; axis < this.channels - 1; axis++)
            {
                place[axis] = (this.texels[at + 1 + axis] & 0xFFFF) / (float) KEPT;
            }

            /* The block is gone when its order is less than how many are */
            float gone = amounts.at(place[0], place[1], place[2]);

            picture.texels[at] = (short) (order == KEPT || gone <= 0F ? KEPT : (int) Math.min(KEPT, order / gone));
        }

        return picture;
    }

    private HolePicture with(float[] orders, Vector3f[] parts, HoleBox box)
    {
        HolePicture picture = new HolePicture(this.width, this.height, parts != null, box, this.tiles, this.blocks);

        picture.writeAll(this.blocks, orders, parts);

        return picture;
    }

    private void writeAll(int[] blocks, float[] orders, Vector3f[] places)
    {
        for (int texel = 0; texel < blocks.length; texel++)
        {
            this.write(texel * this.channels, orders, places, blocks[texel]);
        }
    }

    /** @param block the one of the texel, or -1 for none */
    private void write(int at, float[] orders, Vector3f[] places, int block)
    {
        this.texels[at] = (short) (block < 0 ? KEPT : (int) (orders[block] * KEPT));

        for (int axis = 0; block >= 0 && axis < this.channels - 1; axis++)
        {
            this.texels[at + 1 + axis] = (short) Math.round(this.box.partOf(places[block], axis) * KEPT);
        }
    }

    /**
     * @param s from the side the first corner of the quad is on to the one of the second, 0 to 1
     * @param t from the side of the first two corners to the one of the other two
     * @return the cell that is there, or -1 for none
     */
    static int cellAt(CutMesh cut, int first, int end, float s, float t)
    {
        if (first == end)
        {
            return -1;
        }

        int face = cut.faceOf(first);
        FaceGrid grid = cut.gridOf(face);
        float down = t;
        float along = s;

        if (grid.isTriangle())
        {
            /* The first one has the corners 0, 1 and 2 of the quad, and the other one 0, 2 and 3 */
            boolean second = t > s && cut.faceOf(end - 1) != face;

            for (int cell = first; second && cut.faceOf(cell) == face; cell++)
            {
                first = cell + 1;
            }

            /* With only one, what is past its long side is as what is next to it */
            float over = second ? 0F : Math.max(0F, t - s) * 0.5F;
            float[] mix = second ? new float[] {1F - t, s, t - s} : new float[] {1F - s - over, s - t + over * 2F, t - over};

            grid = cut.gridOf(cut.faceOf(first));
            down = 1F - mix[grid.corners()[0]];
            along = down > 0F ? mix[grid.corners()[2]] / down : 0F;
        }

        int row = Math.min(grid.rows() - 1, (int) (down * grid.rows()));
        int column = Math.min(grid.columns() - 1, (int) (along * grid.columns()));

        return first + row * grid.columns() + column;
    }

    /** The most blocks along an edge of its faces: with too many they are bigger. */
    public int most()
    {
        return this.most;
    }

    public int width()
    {
        return this.width;
    }

    public int height()
    {
        return this.height;
    }

    public int channels()
    {
        return this.channels;
    }

    public HoleBox box()
    {
        return this.box;
    }

    /** @return how many texels across the tile of a face is, with its border */
    public int across(int face)
    {
        return this.tiles[face * 4 + 2] + BORDER * 2;
    }

    /**
     * The numbers of each texel ({@link #channels}), row by row, in 16 bits with no sign. The order goes first: from 0 for the first that goes to all of them for one that stays. Where the block is
     * goes from one side of the box to the other.
     */
    public short[] texels()
    {
        return this.texels;
    }

    /**
     * @param s as in the tile, 0 to 1 from the first corner of the quad to the second one. The corners of a triangle are the first three of a quad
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

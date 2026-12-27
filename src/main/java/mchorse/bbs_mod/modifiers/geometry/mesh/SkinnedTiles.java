package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/**
 * The blocks of a skinned mesh, and the tile each one is on when its holes are told apart ({@link SkinnedHoles}). It only goes with how many blocks there are along each edge, so the pose and the
 * pattern leave it as it is. Zero-UI.
 */
final class SkinnedTiles
{
    private final SkinnedCutter cutter;
    /** The blocks along each edge of the faces that can be cut. */
    final int[] edges;
    /** Those faces cut into all their blocks, or {@code null} when there is none. */
    final CutMesh cells;
    /** The first cell of each of them, and the end of the last one. */
    final int[] starts;
    /** The block of each cell. */
    final int[] cellBlocks;
    /** The mesh with all its blocks. */
    final SkinnedCut whole;
    /** The bone that moves the middle of each block the most, or -1. */
    final int[] bones;
    /** The blocks that are a small face by themselves, and which one of them each block is, or -1. */
    final int[] small;
    private final int[] singles;

    /** @param edges as {@link SkinnedCutter#blocks} gives them */
    SkinnedTiles(SkinnedCutter cutter, int[] edges, int most)
    {
        this.cutter = cutter;
        this.edges = edges;
        this.cells = edges.length == 0 ? null : cutter.topology.cut(Arrays.stream(edges).map((each) -> GeometryDriver.partsOf(1, each, most)).toArray(), false);
        this.starts = this.cells == null ? new int[1] : cutter.pieceStarts(this.cells);
        this.cellBlocks = this.cells == null ? new int[0] : new int[this.cells.cellCount()];
        this.whole = this.cells == null ? cutter.whole : cutter.make(this.cells, edges, this.cellBlocks);
        this.bones = IntStream.range(0, this.whole.blockCount()).map((block) -> this.whole.strongest(block, cutter.bones, cutter.weights)).toArray();
        this.singles = new int[this.bones.length];

        List<Integer> small = new ArrayList<>();

        Arrays.fill(this.singles, -1);

        for (int triangle = 0; triangle < cutter.partners.length; triangle++)
        {
            int block = this.pieceOf(triangle) < 0 ? this.smallOf(triangle) : -1;

            if (block >= 0 && this.singles[block] < 0)
            {
                this.singles[block] = small.size();
                small.add(block);
            }
        }

        this.small = small.stream().mapToInt(Integer::intValue).toArray();
    }

    private int pieceOf(int triangle)
    {
        return this.cells == null ? -1 : this.cutter.pieceOf(triangle);
    }

    /** @return the block of a triangle of a small face */
    private int smallOf(int triangle)
    {
        return this.whole.blockOf(this.whole.first(triangle));
    }

    /**
     * Finds where the vertices of a triangle are.
     *
     * @param triangle the one of the file it was made of
     * @param spots    gets {@link HolePicture#spot} of each vertex
     * @return the block it is on, or -1
     */
    int place(SkinnedCut cut, int triangle, int drawn, HolePicture picture, int[] spots)
    {
        int piece = this.pieceOf(triangle);

        if (piece < 0)
        {
            int block = this.smallOf(triangle);

            /* It is there or not as one */
            Arrays.fill(spots, drawn * 3, drawn * 3 + 3, picture.spot(this.starts.length - 1 + this.singles[block], 0.5F, 0.5F));

            return block;
        }

        float[] places = new float[6];

        this.cutter.place(cut, drawn, piece, places);

        for (int i = 0; i < 3; i++)
        {
            spots[drawn * 3 + i] = picture.spot(piece, places[i * 2], places[i * 2 + 1]);
        }

        int cell = HolePicture.cellAt(this.cells, this.starts[piece], this.starts[piece + 1], (places[0] + places[2] + places[4]) / 3F, (places[1] + places[3] + places[5]) / 3F);

        return cell < 0 ? -1 : this.cellBlocks[cell];
    }

    /**
     * @param triangle as in {@link #place}, and so is {@code drawn}
     * @param weights  how much of each corner of the drawn triangle a place is
     * @return the block that is there, or -1
     */
    int blockAt(SkinnedCut cut, int triangle, int drawn, float[] weights)
    {
        int piece = this.pieceOf(triangle);

        if (piece < 0)
        {
            return this.smallOf(triangle);
        }

        float[] places = new float[6];
        float along = 0F;
        float down = 0F;

        this.cutter.place(cut, drawn, piece, places);

        for (int i = 0; i < 3; i++)
        {
            along += places[i * 2] * weights[i];
            down += places[i * 2 + 1] * weights[i];
        }

        int cell = HolePicture.cellAt(this.cells, this.starts[piece], this.starts[piece + 1], along, down);

        return cell < 0 ? -1 : this.cellBlocks[cell];
    }

    /**
     * @param groups the one of each block
     * @return the blocks along the edges of the faces that go with several groups, which have to be cut for each of their triangles to be of one, or {@code null} when there is none
     */
    int[] shared(int[] groups)
    {
        int[] shared = new int[this.edges.length];
        int[] faces = this.cells == null ? new int[1] : this.cells.faceStarts();
        boolean any = false;

        for (int face = 0; face < faces.length - 1; face++)
        {
            int group = -1;
            boolean several = false;

            for (int cell = faces[face]; cell < faces[face + 1]; cell++)
            {
                int other = groups[this.cellBlocks[cell]];

                several |= group >= 0 && other >= 0 && other != group;
                group = other >= 0 ? other : group;
            }

            for (int edge : several ? this.cutter.topology.faceEdges.get(face) : new int[0])
            {
                shared[edge] = this.edges[edge];
                any |= this.edges[edge] > 1;
            }
        }

        return any ? shared : null;
    }
}

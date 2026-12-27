package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.Arrays;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * What is left of a mesh to draw: triangles with nothing shared, as the buffers take them. It is read and never changed. Zero-UI.
 *
 * @param positions three for each corner, in the space the faces were given in
 * @param rest      the same before they were moved, for what is measured there (a gradient, that would slide)
 * @param uvs       two for each corner
 * @param middles   two for each corner: the middle on the texture of the whole face it was cut from
 * @param sources   for each triangle, the one it was cut from
 * @param first     the first corner of each piece
 * @param count     the corners of each piece; 0 for one that is all left out
 * @param drawn     for each triangle of a mesh with nothing left out, whether it is really drawn; {@code null} when all of them are
 * @param blocks    for each triangle of the same mesh, the block it is of; {@code null} when that is not known, or all of them are drawn
 * @param unholed   gives the same mesh with nothing left out, or {@code null} when it is this one ({@link #whole})
 * @param spots     where each corner is on a picture of holes with a tile for each face ({@link HolePicture#spot}); {@code null} for a mesh with something left out
 */
public record DeformedMesh(float[] positions, float[] rest, float[] normals, float[] uvs, float[] middles, int[] sources, int[] first, int[] count, boolean[] drawn, GeometryBlock[] blocks, Supplier<DeformedMesh> unholed, Function<HolePicture, int[]> spots)
{
    /** Takes the triangles in the order of their pieces. */
    static final class Writer
    {
        private final float[] positions;
        private final float[] rest;
        private final float[] normals;
        private final float[] uvs;
        private final float[] middles;
        private final int[] sources;
        private final int[] first;
        private final int[] count;
        private int corners;

        /** @param triangles the most there can be */
        Writer(int pieces, int triangles)
        {
            this.positions = new float[triangles * 9];
            this.rest = new float[triangles * 9];
            this.normals = new float[triangles * 9];
            this.uvs = new float[triangles * 6];
            this.middles = new float[triangles * 6];
            this.sources = new int[triangles];
            this.first = new int[pieces];
            this.count = new int[pieces];
        }

        void triangle(int piece, int source)
        {
            if (this.count[piece] == 0)
            {
                this.first[piece] = this.corners;
            }

            this.count[piece] += 3;
            this.sources[this.corners / 3] = source;
        }

        void corner(float[] positions, float[] rest, int position, float[] normals, int normal, float[] uvs, int uv, float[] middle)
        {
            int three = this.corners * 3;
            int two = this.corners * 2;

            for (int axis = 0; axis < 3; axis++)
            {
                this.positions[three + axis] = positions[position + axis];
                this.rest[three + axis] = rest[position + axis];
                this.normals[three + axis] = normals[normal + axis];
            }

            for (int axis = 0; axis < 2; axis++)
            {
                this.uvs[two + axis] = uvs[uv + axis];
                this.middles[two + axis] = middle[axis];
            }

            this.corners += 1;
        }

        DeformedMesh finish(Function<HolePicture, int[]> spots)
        {
            for (int i = 0, at = 0; i < this.first.length; i++)
            {
                if (this.count[i] == 0)
                {
                    this.first[i] = at;
                }

                at = this.first[i] + this.count[i];
            }

            return new DeformedMesh(
                Arrays.copyOf(this.positions, this.corners * 3), Arrays.copyOf(this.rest, this.corners * 3), Arrays.copyOf(this.normals, this.corners * 3),
                Arrays.copyOf(this.uvs, this.corners * 2), Arrays.copyOf(this.middles, this.corners * 2), Arrays.copyOf(this.sources, this.corners / 3), this.first, this.count, null, null, null, spots
            );
        }
    }

    /** The same triangles somewhere else; the rest is shared. */
    DeformedMesh at(float[] positions, float[] normals)
    {
        return new DeformedMesh(positions, this.rest, normals, this.uvs, this.middles, this.sources, this.first, this.count, this.drawn, this.blocks, this.unholed, this.spots);
    }

    DeformedMesh holed(Supplier<DeformedMesh> unholed)
    {
        return new DeformedMesh(this.positions, this.rest, this.normals, this.uvs, this.middles, this.sources, this.first, this.count, null, null, unholed, null);
    }

    /** A mesh with only where its triangles were and are, for what is stuck to them: it is not for drawing. */
    static DeformedMesh surface(float[] positions, float[] rest, int[] sources, boolean[] drawn, GeometryBlock[] blocks)
    {
        float[] none = new float[0];

        return new DeformedMesh(positions, rest, none, none, none, sources, new int[] {0}, new int[] {positions.length / 3}, drawn, blocks, null, null);
    }

    DeformedMesh drawn(boolean[] drawn, GeometryBlock[] blocks)
    {
        return new DeformedMesh(this.positions, this.rest, this.normals, this.uvs, this.middles, this.sources, this.first, this.count, drawn, blocks, this.unholed, this.spots);
    }

    /** Whether there is something of it, drawn or not. */
    boolean hasFaces()
    {
        return this.unholed != null || this.positions.length > 0;
    }

    /** @return the mesh with the blocks that are left out too, and which ones they are ({@link #drawn()}), for what follows its surface: it goes on over the holes */
    public DeformedMesh whole()
    {
        return this.unholed == null ? this : this.unholed.get();
    }

    public int corners()
    {
        return this.positions.length / 3;
    }
}

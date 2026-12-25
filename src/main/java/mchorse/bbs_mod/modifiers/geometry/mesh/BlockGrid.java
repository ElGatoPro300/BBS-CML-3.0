package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

import java.util.Arrays;
import java.util.function.Predicate;

/** The blocks of a face, over the grid it is cut into. When nobody says how many there are, each cell is one. Zero-UI. */
final class BlockGrid
{
    private final FaceGrid grid;
    private final int rows;
    private final int columns;

    /** @param parts the blocks along the edge that leaves each corner of the face, 0 for the ones nobody asked about */
    BlockGrid(FaceGrid grid, int[] parts)
    {
        int[] corners = grid.corners();
        int rows = Math.max(parts[corners[1]], parts[corners[3]]);
        int columns = grid.isTriangle() ? parts[corners[2]] : Math.max(parts[corners[0]], parts[corners[2]]);

        this.grid = grid;
        this.rows = rows <= 0 ? grid.rows() : Math.min(rows, grid.rows());
        this.columns = columns <= 0 ? grid.columns() : Math.min(columns, grid.columns());
    }

    /** @return the block of a cell of the grid, from 0 to {@link #size} */
    int of(int row, int column)
    {
        return row * this.rows / this.grid.rows() * this.columns + column * this.columns / this.grid.columns();
    }

    int size()
    {
        return this.rows * this.columns;
    }

    /**
     * @param index the face of the mesh this is the grid of
     * @param shell where the face is around its bone, or {@code null} when it is of the bone
     */
    boolean[] choose(GeometryMesh mesh, int index, ShellSpace shell, Predicate<GeometryBlock> keeps)
    {
        GeometryFace face = mesh.faces().get(index);
        String bone = mesh.bone(face.corners()[0]);
        Vector3f normal = normal(mesh, face);
        boolean[] kept = new boolean[this.size()];

        for (int i = 0; i < kept.length; i++)
        {
            int row = i / this.columns;
            int column = i % this.columns;
            Vector3f centre = new Vector3f();
            float[] weights = this.middle(i, face.corners().length);

            for (int corner = 0; corner < weights.length; corner++)
            {
                centre.fma(weights[corner], corner(mesh, face, corner));
            }

            kept[i] = keeps.test(new GeometryBlock(bone, face.piece(), index, row, column, shell == null ? centre : shell.inside(centre), normal));
        }

        return kept;
    }

    /** @return how much of each corner of the face the middle of a block is, in as many numbers as the face has corners */
    float[] middle(int block, int corners)
    {
        float down = (block / this.columns + 0.5F) / this.rows;
        float along = (block % this.columns + 0.5F) / this.columns;
        int[] at = this.grid.corners();
        float[] weights = new float[corners];

        weights[at[0]] += (1F - along) * (1F - down);
        weights[at[1]] += along * (1F - down);
        weights[at[2]] += along * down;
        weights[at[3]] += (1F - along) * down;

        return weights;
    }

    private static Vector3f normal(GeometryMesh mesh, GeometryFace face)
    {
        Vector3f first = corner(mesh, face, 0);
        Vector3f normal = corner(mesh, face, 1).sub(first).cross(corner(mesh, face, 2).sub(first)).normalize();

        return normal.isFinite() ? normal : normal.zero();
    }

    private static Vector3f corner(GeometryMesh mesh, GeometryFace face, int corner)
    {
        int at = face.corners()[corner] * 3;

        return new Vector3f(Arrays.copyOfRange(mesh.positions(), at, at + 3));
    }
}

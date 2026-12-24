package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

import java.util.Arrays;
import java.util.function.Predicate;

/** The blocks of a face, over the grid it is cut into. When nobody says how many there are, each cell is one. Zero-UI. */
final class BlockGrid
{
    private final GeometryMesh mesh;
    private final int face;
    private final FaceGrid grid;
    private final int rows;
    private final int columns;

    /** @param parts the blocks along the edge that leaves each corner of the face, 0 for the ones nobody asked about */
    BlockGrid(GeometryMesh mesh, int face, FaceGrid grid, int[] parts)
    {
        int[] corners = grid.corners();
        int rows = Math.max(parts[corners[1]], parts[corners[3]]);
        int columns = grid.isTriangle() ? parts[corners[2]] : Math.max(parts[corners[0]], parts[corners[2]]);

        this.mesh = mesh;
        this.face = face;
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

    /** @param shell where the face is around its bone, or {@code null} when it is of the bone */
    boolean[] choose(ShellSpace shell, Predicate<GeometryBlock> keeps)
    {
        GeometryFace face = this.mesh.faces().get(this.face);
        String bone = this.mesh.bone(face.corners()[0]);
        Vector3f normal = this.normal(face);
        boolean[] kept = new boolean[this.size()];

        for (int i = 0; i < kept.length; i++)
        {
            int row = i / this.columns;
            int column = i % this.columns;
            Vector3f centre = this.centre(face, (row + 0.5F) / this.rows, (column + 0.5F) / this.columns);

            kept[i] = keeps.test(new GeometryBlock(bone, face.piece(), this.face, row, column, shell == null ? centre : shell.inside(centre), normal));
        }

        return kept;
    }

    private Vector3f centre(GeometryFace face, float down, float along)
    {
        int[] at = this.grid.corners();
        float[] weights = {(1F - along) * (1F - down), along * (1F - down), along * down, (1F - along) * down};
        Vector3f centre = new Vector3f();

        for (int i = 0; i < 4; i++)
        {
            centre.fma(weights[i], this.corner(face, at[i]));
        }

        return centre;
    }

    private Vector3f normal(GeometryFace face)
    {
        Vector3f first = this.corner(face, 0);
        Vector3f normal = this.corner(face, 1).sub(first).cross(this.corner(face, 2).sub(first)).normalize();

        return normal.isFinite() ? normal : normal.zero();
    }

    private Vector3f corner(GeometryFace face, int corner)
    {
        int at = face.corners()[corner] * 3;

        return new Vector3f(Arrays.copyOfRange(this.mesh.positions(), at, at + 3));
    }
}

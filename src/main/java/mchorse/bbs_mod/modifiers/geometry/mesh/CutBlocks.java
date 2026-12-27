package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The blocks of all the faces of a cut mesh, at rest. They are the same wherever the mesh is moved to, so they are found once for each cut. Zero-UI.
 *
 * @param parts  the blocks along each edge they were made with
 * @param ofCell the one each cell is of
 */
record CutBlocks(int[] parts, List<GeometryBlock> all, int[] ofCell)
{
    /** @param shell where the mesh is around its bones, or {@code null} when it is theirs */
    static CutBlocks of(GeometryMesh mesh, CutMesh cut, int[] parts, ShellSpace shell)
    {
        List<GeometryBlock> all = new ArrayList<>();
        int[] ofCell = new int[cut.cellCount()];
        BlockGrid grid = null;
        int first = 0;

        for (int cell = 0, last = -1; cell < ofCell.length; cell++)
        {
            int face = cut.faceOf(cell);

            if (face != last)
            {
                grid = new BlockGrid(cut.gridOf(face), Arrays.stream(mesh.edgesOf(face)).map((edge) -> parts[edge]).toArray());
                first = all.size();
                last = face;
                grid.addTo(all, mesh, face, shell);
            }

            ofCell[cell] = first + grid.of(cut.rowOf(cell), cut.columnOf(cell));
        }

        return new CutBlocks(parts, all, ofCell);
    }
}

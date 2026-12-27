package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.Arrays;

/**
 * Which cells of a cut mesh are drawn, and the places and the normals those have: the other ones do not have to be moved. Zero-UI.
 */
final class CutKept
{
    private final CutMesh cut;
    private final boolean[] cells;
    /** Whether the same ones are asked for again in other poses, so it is worth keeping what is made of them. */
    private final boolean lasting;
    private int[] places;
    private int[] normals;

    CutKept(CutMesh cut, boolean[] cells, boolean lasting)
    {
        this.cut = cut;
        this.cells = cells;
        this.lasting = lasting;
    }

    boolean[] cells()
    {
        return this.cells;
    }

    boolean isLasting()
    {
        return this.lasting;
    }

    int[] places()
    {
        this.gather();

        return this.places;
    }

    int[] normals()
    {
        this.gather();

        return this.normals;
    }

    private void gather()
    {
        if (this.places != null)
        {
            return;
        }

        boolean[] places = new boolean[this.cut.places().size()];
        boolean[] normals = new boolean[this.cut.normals().size()];

        for (int cell = 0; cell < this.cells.length; cell++)
        {
            for (int point : this.cells[cell] ? this.cut.pointsOf(cell) : new int[0])
            {
                places[this.cut.placeOf(point)] = true;
                normals[this.cut.normalOf(point)] = true;
            }
        }

        this.places = indices(places);
        this.normals = indices(normals);
    }

    private static int[] indices(boolean[] chosen)
    {
        int[] indices = new int[chosen.length];
        int count = 0;

        for (int i = 0; i < chosen.length; i++)
        {
            if (chosen[i])
            {
                indices[count] = i;
                count += 1;
            }
        }

        return Arrays.copyOf(indices, count);
    }
}

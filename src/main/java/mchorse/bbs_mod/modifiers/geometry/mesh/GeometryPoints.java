package mchorse.bbs_mod.modifiers.geometry.mesh;

import java.util.List;

/**
 * The points of a bone, for a deform to move. The ones that stand at one place are only there once, unless the cells split. Zero-UI.
 */
public final class GeometryPoints
{
    private final String bone;
    private final float[] positions;
    private final List<GeometryCell> cells;

    /** @param cells the cell of each point, or {@code null} when the cells share them */
    GeometryPoints(String bone, float[] positions, List<GeometryCell> cells)
    {
        this.bone = bone;
        this.positions = positions;
        this.cells = cells;
    }

    public String bone()
    {
        return this.bone;
    }

    public int size()
    {
        return this.positions.length / 3;
    }

    /** Three for each point, in the space of the root of the form, as the deforms before this one left them. They are changed in place. */
    public float[] positions()
    {
        return this.positions;
    }

    /** @return the cell a point is of, or {@code null} when it is shared by several */
    public GeometryCell cell(int point)
    {
        return this.cells == null ? null : this.cells.get(point);
    }
}

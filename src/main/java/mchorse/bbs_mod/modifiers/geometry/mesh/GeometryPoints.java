package mchorse.bbs_mod.modifiers.geometry.mesh;

import mchorse.bbs_mod.modifiers.geometry.GeometryPiece;

import org.joml.Vector3f;

import java.util.List;

/**
 * The points of a bone, for a deform to move. The ones that stand at one place are only there once, unless the cells split. Zero-UI.
 */
public final class GeometryPoints
{
    private final String bone;
    private final float[] positions;
    private final List<GeometryCell> cells;
    private final BoneDeform deform;

    /**
     * @param cells  the cell of each point, or {@code null} when the cells share them
     * @param deform what is being done to the bone
     */
    GeometryPoints(String bone, float[] positions, List<GeometryCell> cells, BoneDeform deform)
    {
        this.bone = bone;
        this.positions = positions;
        this.cells = cells;
        this.deform = deform;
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

    /** @return what the points are of, as it is posed: the limb, or what it holds */
    public GeometryPiece.Part body()
    {
        return this.deform.body();
    }

    /** Takes a point from the space of the root of the form to its place on the body at rest, see {@link BoneDeform#rest}. */
    public Vector3f rest(Vector3f point)
    {
        this.deform.rest(point, null);

        return point;
    }

    /** @return the cell a point is of, or {@code null} when it is shared by several */
    public GeometryCell cell(int point)
    {
        return this.cells == null ? null : this.cells.get(point);
    }
}

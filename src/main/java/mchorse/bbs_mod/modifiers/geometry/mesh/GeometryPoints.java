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
    private final float[] rests;

    /**
     * @param cells  the cell of each point, or {@code null} when the cells share them
     * @param deform what is being done to the bone
     */
    GeometryPoints(String bone, float[] positions, List<GeometryCell> cells, BoneDeform deform)
    {
        this(bone, positions, cells, deform, null);
    }

    /** @param rests where each point is when nothing poses it, in blocks, or {@code null} when {@link BoneDeform#rest} has to find it */
    GeometryPoints(String bone, float[] positions, List<GeometryCell> cells, BoneDeform deform, float[] rests)
    {
        this.rests = rests;
        this.bone = bone;
        this.positions = positions;
        this.cells = cells;
        this.deform = deform;
    }

    /** The very same points, for deforms that see them in another space. */
    GeometryPoints as(BoneDeform deform)
    {
        return new GeometryPoints(this.bone, this.positions, this.cells, deform, this.rests);
    }

    /** The very same points as some more of the limb they hang from, for what has to be alike in both, or these ones when they hang from none. */
    public GeometryPoints ofLimb()
    {
        return this.deform.limb() == null ? this : new GeometryPoints(this.bone, this.positions, this.cells, this.deform.limb());
    }

    BoneDeform deform()
    {
        return this.deform;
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

    /**
     * @param at where the point is in the space of the root of the form; it gets its place on the body at rest, see {@link BoneDeform#rest}
     */
    public Vector3f rest(int point, Vector3f at)
    {
        if (this.rests != null)
        {
            return at.set(this.rests[point * 3], this.rests[point * 3 + 1], this.rests[point * 3 + 2]);
        }

        this.deform.rest(at, null);

        return at;
    }

    /** @return the cell a point is of, or {@code null} when it is shared by several */
    public GeometryCell cell(int point)
    {
        return this.cells == null ? null : this.cells.get(point);
    }
}

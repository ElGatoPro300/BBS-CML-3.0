package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A part of a face once it is cut: the same one in every frame while the cuts are the same. Zero-UI.
 */
public final class GeometryCell
{
    private final GeometryMesh mesh;
    private final CutMesh cut;
    private final int index;

    GeometryCell(GeometryMesh mesh, CutMesh cut, int index)
    {
        this.mesh = mesh;
        this.cut = cut;
        this.index = index;
    }

    public int index()
    {
        return this.index;
    }

    /** The bone of the first corner of its face. */
    public String bone()
    {
        return this.mesh.bone(this.geometryFace().corners()[0]);
    }

    public int piece()
    {
        return this.geometryFace().piece();
    }

    /** The face it is of, counted over the whole mesh. */
    public int face()
    {
        return this.cut.faceOf(this.index);
    }

    /** Its row in the grid of the face, from 0. */
    public int row()
    {
        return this.cut.rowOf(this.index);
    }

    public int column()
    {
        return this.cut.columnOf(this.index);
    }

    /** The rows of the grid of the face. */
    public int rows()
    {
        return this.cut.gridOf(this.face()).rows();
    }

    public int columns()
    {
        return this.cut.gridOf(this.face()).columns();
    }

    /** Its middle at rest, in the space of the faces. */
    public Vector3f centre()
    {
        Vector3f centre = new Vector3f();
        int[] points = this.cut.pointsOf(this.index);
        int first = points[0] == points[1] ? 1 : 0;

        for (int i = first; i < 4; i++)
        {
            centre.add(this.cut.position(this.mesh, points[i], new Vector3f()));
        }

        return centre.div(4 - first);
    }

    /** Its middle on the texture. */
    public Vector2f uv()
    {
        Vector2f middle = new Vector2f();
        int[] points = this.cut.pointsOf(this.index);
        int first = points[0] == points[1] ? 1 : 0;

        for (int i = first; i < 4; i++)
        {
            middle.add(this.cut.uv(this.mesh, points[i], new Vector2f()));
        }

        return middle.div(4 - first);
    }

    private GeometryFace geometryFace()
    {
        return this.mesh.faces().get(this.face());
    }
}

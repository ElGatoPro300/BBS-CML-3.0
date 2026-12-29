package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Vector3f;

import java.util.List;
import java.util.function.IntPredicate;

/** Tells the faces that can be the closest one to something in a box: no closer than all of the box is from another. */
final class SurfaceReach
{
    private final Vector3f min;
    private final Vector3f max;
    private final float[] nearest;
    private float reach = Float.MAX_VALUE;

    /** @return which faces of a mesh those can be, before anything moves them */
    static IntPredicate near(GeometryMesh mesh, Vector3f min, Vector3f max)
    {
        List<GeometryFace> faces = mesh.faces();
        SurfaceReach reach = new SurfaceReach(min, max, faces.size());
        Vector3f corner = new Vector3f();

        for (int i = 0; i < faces.size(); i++)
        {
            Vector3f low = new Vector3f(Float.MAX_VALUE);
            Vector3f high = new Vector3f(-Float.MAX_VALUE);

            for (int each : faces.get(i).corners())
            {
                GeometrySurface.point(mesh.positions(), each, corner);
                low.min(corner);
                high.max(corner);
            }

            /* Flat along two axes is a line */
            Vector3f size = new Vector3f(high).sub(low);

            reach.add(i, low, high, size.x * size.y + size.y * size.z + size.z * size.x <= 0F);
        }

        return reach::has;
    }

    SurfaceReach(Vector3f min, Vector3f max, int faces)
    {
        this.min = min;
        this.max = max;
        this.nearest = new float[faces];
    }

    /** Adds a face made of triangles, from one corner to another that is not of it. One without area is nowhere. */
    void add(int face, float[] corners, int first, int end)
    {
        Vector3f low = new Vector3f(Float.MAX_VALUE);
        Vector3f high = new Vector3f(-Float.MAX_VALUE);
        Vector3f corner = new Vector3f();
        boolean empty = true;

        for (int i = first; i < end; i++)
        {
            low.min(GeometrySurface.point(corners, i, corner));
            high.max(corner);
            empty &= (i - first) % 3 != 0 || !hasArea(corners, i);
        }

        this.add(face, low, high, empty);
    }

    void add(int face, Vector3f low, Vector3f high, boolean empty)
    {
        this.nearest[face] = empty ? Float.MAX_VALUE : apart(this.min, this.max, low, high, false);
        this.reach = empty ? this.reach : Math.min(this.reach, apart(this.min, this.max, low, high, true));
    }

    boolean has(int face)
    {
        return this.nearest[face] <= this.reach && this.nearest[face] < Float.MAX_VALUE;
    }

    private static boolean hasArea(float[] corners, int i)
    {
        Vector3f from = GeometrySurface.point(corners, i, new Vector3f());
        Vector3f a = GeometrySurface.point(corners, i + 1, new Vector3f()).sub(from);
        Vector3f normal = a.cross(GeometrySurface.point(corners, i + 2, new Vector3f()).sub(from)).normalize();

        return normal.isFinite();
    }

    /** The square of the least, or of the most, two boxes can be apart. */
    private static float apart(Vector3f minA, Vector3f maxA, Vector3f minB, Vector3f maxB, boolean most)
    {
        float all = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float before = minA.get(axis) - maxB.get(axis);
            float after = minB.get(axis) - maxA.get(axis);
            float way = most ? Math.max(Math.abs(before), Math.abs(after)) : Math.max(0F, Math.max(before, after));

            all += way * way;
        }

        return all;
    }
}

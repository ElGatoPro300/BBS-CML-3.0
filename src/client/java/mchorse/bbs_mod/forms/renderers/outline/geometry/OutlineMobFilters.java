package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.modifiers.outlinegeometry.OutlineGeometryStyle;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** The filters that decide which faces of the shell of a mob are made, over its collected cuboids (see {@link OutlineMobShells}). Pure geometry. */
final class OutlineMobFilters
{
    private static final float EPSILON = 1.0E-5F;

    private OutlineMobFilters()
    {}

    /**
     * The faces of the shell that are made for a layer, for the cuboids a filter touches (a cuboid not in the map keeps all six): the minimum block size leaves out
     * a small cuboid enclosed by a larger one (the inner layer of a mob with a second layer around it), and omit inner faces a face whose center is inside another
     * cuboid (a joint between two).
     */
    static Map<OutlineMobCuboid, boolean[]> select(List<OutlineMobCuboid> all, OutlineGeometryStyle style, float grow)
    {
        Map<OutlineMobCuboid, boolean[]> keep = new IdentityHashMap<>();

        if (style.minBlock() <= 0F && !style.omitInner() && style.walls())
        {
            return keep;
        }

        int count = all.size();
        Matrix4f[] inverses = new Matrix4f[count];
        float[] largest = new float[count];

        for (int i = 0; i < count; i++)
        {
            OutlineMobCuboid cuboid = all.get(i);

            inverses[i] = new Matrix4f(cuboid.matrix).invert();
            largest[i] = Math.max(cuboid.box[3] - cuboid.box[0], Math.max(cuboid.box[4] - cuboid.box[1], cuboid.box[5] - cuboid.box[2]));
        }

        Vector3f point = new Vector3f();

        for (int i = 0; i < count; i++)
        {
            OutlineMobCuboid cuboid = all.get(i);
            boolean[] faces = new boolean[OutlineShellBuilder.NORMALS.length];

            Arrays.fill(faces, true);

            if (style.minBlock() > 0F && largest[i] < style.minBlock() && enclosed(all, i, inverses, largest, point))
            {
                Arrays.fill(faces, false);
            }
            else if (style.omitInner())
            {
                for (int face = 0; face < faces.length; face++)
                {
                    faces[face] = !buried(all, i, face, grow, inverses, point);
                }
            }

            /* Without walls a flat part keeps only its two big faces: the ones around the edge of its thin box are its walls */
            if (!style.walls())
            {
                int flat = flatAxis(cuboid);

                for (int face = 0; flat >= 0 && face < faces.length; face++)
                {
                    int axis = OutlineShellBuilder.NORMALS[face][0] != 0F ? 0 : OutlineShellBuilder.NORMALS[face][1] != 0F ? 1 : 2;

                    faces[face] &= axis == flat;
                }
            }

            keep.put(cuboid, faces);
        }

        return keep;
    }

    /** @return the axis along which the cuboid has no thickness, or -1 when it is not flat (or flat along more than one) */
    private static int flatAxis(OutlineMobCuboid cuboid)
    {
        int flat = -1;

        for (int axis = 0; axis < 3; axis++)
        {
            if (cuboid.box[3 + axis] - cuboid.box[axis] < 1.0E-3F)
            {
                if (flat >= 0)
                {
                    return -1;
                }

                flat = axis;
            }
        }

        return flat;
    }

    /** Whether all the corners of a cuboid are inside (or on the boundary of) a larger one. */
    private static boolean enclosed(List<OutlineMobCuboid> all, int index, Matrix4f[] inverses, float[] largest, Vector3f point)
    {
        OutlineMobCuboid cuboid = all.get(index);

        for (int other = 0; other < all.size(); other++)
        {
            if (other == index || largest[other] <= largest[index])
            {
                continue;
            }

            boolean inside = true;

            for (int bits = 0; bits < 8 && inside; bits++)
            {
                point.set((bits & 1) == 0 ? cuboid.box[0] / 16F : cuboid.box[3] / 16F, (bits & 2) == 0 ? cuboid.box[1] / 16F : cuboid.box[4] / 16F, (bits & 4) == 0 ? cuboid.box[2] / 16F : cuboid.box[5] / 16F);
                cuboid.matrix.transformPosition(point);
                inverses[other].transformPosition(point);

                inside = within(point, all.get(other).box, -EPSILON);
            }

            if (inside)
            {
                return true;
            }
        }

        return false;
    }

    /** Whether the center of a face of the shell of a cuboid is strictly inside another cuboid. */
    private static boolean buried(List<OutlineMobCuboid> all, int index, int face, float grow, Matrix4f[] inverses, Vector3f point)
    {
        OutlineMobCuboid cuboid = all.get(index);
        int axis = OutlineShellBuilder.NORMALS[face][0] != 0F ? 0 : OutlineShellBuilder.NORMALS[face][1] != 0F ? 1 : 2;
        boolean max = OutlineShellBuilder.NORMALS[face][axis] > 0F;

        point.set((cuboid.box[0] + cuboid.box[3]) / 32F, (cuboid.box[1] + cuboid.box[4]) / 32F, (cuboid.box[2] + cuboid.box[5]) / 32F);
        point.setComponent(axis, (max ? cuboid.box[3 + axis] : cuboid.box[axis]) / 16F + (max ? grow : -grow));
        cuboid.matrix.transformPosition(point);

        Vector3f local = new Vector3f();

        for (int other = 0; other < all.size(); other++)
        {
            if (other != index && within(inverses[other].transformPosition(local.set(point)), all.get(other).box, EPSILON))
            {
                return true;
            }
        }

        return false;
    }

    /** Whether a point (in blocks) is inside a box (in sixteenths), with a margin: positive for strictly inside, negative to accept the boundary. */
    private static boolean within(Vector3f point, float[] box, float margin)
    {
        return point.x > box[0] / 16F + margin && point.x < box[3] / 16F - margin
            && point.y > box[1] / 16F + margin && point.y < box[4] / 16F - margin
            && point.z > box[2] / 16F + margin && point.z < box[5] / 16F - margin;
    }
}

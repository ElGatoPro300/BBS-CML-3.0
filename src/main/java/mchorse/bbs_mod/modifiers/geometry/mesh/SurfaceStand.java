package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix3f;
import org.joml.Vector3f;

/**
 * How the surface stands around each normal of a cut mesh: the way the cells there face on average, the bigger ones more, and two directions along one of them.
 * A normal is kept by how it leans on that, and found again once the surface moved. Zero-UI.
 */
final class SurfaceStand
{
    private static final int SIZE = 9;

    private SurfaceStand()
    {}

    /** @return the three directions of each normal, one after the other; the last one is 0 where there is no area */
    static float[] of(CutMesh cut, float[] positions)
    {
        float[] stands = new float[cut.normals().size() * SIZE];
        float[] biggest = new float[cut.normals().size()];

        for (int cell = 0; cell < cut.cellCount(); cell++)
        {
            int[] points = cut.pointsOf(cell);
            int a = cut.placeOf(points[0]) * 3;
            int b = cut.placeOf(points[1]) * 3;
            int c = cut.placeOf(points[2]) * 3;
            int d = cut.placeOf(points[3]) * 3;

            /* The two diagonals, whose cross is twice the area, also when two of the corners are one */
            float x1 = positions[c] - positions[a];
            float y1 = positions[c + 1] - positions[a + 1];
            float z1 = positions[c + 2] - positions[a + 2];
            float x2 = positions[d] - positions[b];
            float y2 = positions[d + 1] - positions[b + 1];
            float z2 = positions[d + 2] - positions[b + 2];
            float x = y1 * z2 - z1 * y2;
            float y = z1 * x2 - x1 * z2;
            float z = x1 * y2 - y1 * x2;

            for (int i = points[0] == points[1] ? 1 : 0; i < 4; i++)
            {
                int normal = cut.normalOf(points[i]);
                int at = normal * SIZE;

                stands[at + 6] += x;
                stands[at + 7] += y;
                stands[at + 8] += z;

                /* The first cell with an area, which is the same one before and after the surface moves */
                if (biggest[normal] == 0F && x * x + y * y + z * z > 0F)
                {
                    biggest[normal] = 1F;
                    stands[at] = x1;
                    stands[at + 1] = y1;
                    stands[at + 2] = z1;
                    stands[at + 3] = x2;
                    stands[at + 4] = y2;
                    stands[at + 5] = z2;
                }
            }
        }

        for (int at = 0; at < stands.length; at += SIZE)
        {
            straighten(stands, at);
        }

        return stands;
    }

    /** Leaves the third direction with a length of 1, and the other two along the plane it faces. */
    private static void straighten(float[] stands, int at)
    {
        float x = stands[at + 6];
        float y = stands[at + 7];
        float z = stands[at + 8];
        float length = (float) Math.sqrt(x * x + y * y + z * z);

        if (!(length > 0F))
        {
            return;
        }

        x /= length;
        y /= length;
        z /= length;
        stands[at + 6] = x;
        stands[at + 7] = y;
        stands[at + 8] = z;

        for (int i = at; i < at + 6; i += 3)
        {
            float out = stands[i] * x + stands[i + 1] * y + stands[i + 2] * z;

            stands[i] -= x * out;
            stands[i + 1] -= y * out;
            stands[i + 2] -= z * out;
        }
    }

    /** @return how each normal leans on where it stands */
    static float[] lean(float[] stands, float[] normals)
    {
        float[] leaning = new float[normals.length];

        for (int i = 0; i < normals.length; i++)
        {
            int at = i / 3 * SIZE + i % 3 * 3;
            int normal = i / 3 * 3;

            leaning[i] = stands[at] * normals[normal] + stands[at + 1] * normals[normal + 1] + stands[at + 2] * normals[normal + 2];
        }

        return leaning;
    }

    /** @return the normals that lean like that on another surface; the ones at rest where it has no area */
    static float[] stand(float[] stands, float[] leaning, float[] rest)
    {
        float[] normals = rest.clone();
        Matrix3f rows = new Matrix3f();
        Vector3f normal = new Vector3f();

        for (int i = 0; i < normals.length; i += 3)
        {
            int at = i * 3;

            /* The directions are rows here: what is wanted is the vector that gives the same three numbers with them */
            rows.set(
                stands[at], stands[at + 3], stands[at + 6],
                stands[at + 1], stands[at + 4], stands[at + 7],
                stands[at + 2], stands[at + 5], stands[at + 8]
            ).invert().transform(normal.set(leaning[i], leaning[i + 1], leaning[i + 2])).normalize();

            if (normal.isFinite())
            {
                normals[i] = normal.x;
                normals[i + 1] = normal.y;
                normals[i + 2] = normal.z;
            }
        }

        return normals;
    }
}

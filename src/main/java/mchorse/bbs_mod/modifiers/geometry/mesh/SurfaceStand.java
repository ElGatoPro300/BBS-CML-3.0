package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * How the surface stands around each normal of a cut mesh: the way the cells there face on average, the bigger ones more, and two directions along one of them.
 * A normal is kept by how it leans on that, and found again once the surface moved. Zero-UI.
 */
final class SurfaceStand
{
    private static final int SIZE = 9;

    private SurfaceStand()
    {}

    /**
     * @return the cell around each normal that covers the most when it is looked at from where the surface faces there, or -1. It is chosen once, so a normal
     *         is measured with the same one before and after the surface moves
     */
    static int[] choose(CutMesh cut, float[] positions)
    {
        int[] cells = new int[cut.normals().size()];
        float[] biggest = new float[cells.length];
        float[] diagonals = new float[SIZE];

        Arrays.fill(cells, -1);

        float[] facing = of(cut, positions, cells);

        for (int cell = 0; cell < cut.cellCount(); cell++)
        {
            measure(cut, cell, positions, diagonals);

            for (int point : cut.pointsOf(cell))
            {
                int normal = cut.normalOf(point);
                int at = normal * SIZE + 6;
                float covered = facing[at] * diagonals[6] + facing[at + 1] * diagonals[7] + facing[at + 2] * diagonals[8];

                if (covered > biggest[normal])
                {
                    biggest[normal] = covered;
                    cells[normal] = cell;
                }
            }
        }

        return cells;
    }

    /** @param out gets the two diagonals of the cell and their cross, whose length is twice the area, also for one with three points */
    private static void measure(CutMesh cut, int cell, float[] positions, float[] out)
    {
        int[] points = cut.pointsOf(cell);

        if (points.length < 3)
        {
            Arrays.fill(out, 0F);

            return;
        }

        int a = cut.placeOf(points[0]) * 3;
        int b = cut.placeOf(points[1]) * 3;
        int c = cut.placeOf(points[2]) * 3;
        int d = cut.placeOf(points[points.length - 1]) * 3;

        for (int axis = 0; axis < 3; axis++)
        {
            out[axis] = positions[c + axis] - positions[a + axis];
            out[axis + 3] = positions[d + axis] - positions[b + axis];
        }

        out[6] = out[1] * out[5] - out[2] * out[4];
        out[7] = out[2] * out[3] - out[0] * out[5];
        out[8] = out[0] * out[4] - out[1] * out[3];
    }

    /**
     * @param cells the ones of {@link #choose}
     * @return the three directions of each normal, one after the other; the last one is 0 where there is no area
     */
    static float[] of(CutMesh cut, float[] positions, int[] cells)
    {
        float[] stands = new float[cells.length * SIZE];
        float[] diagonals = new float[SIZE];

        for (int cell = 0; cell < cut.cellCount(); cell++)
        {
            measure(cut, cell, positions, diagonals);

            for (int point : cut.pointsOf(cell))
            {
                int normal = cut.normalOf(point);
                int at = normal * SIZE;

                stands[at + 6] += diagonals[6];
                stands[at + 7] += diagonals[7];
                stands[at + 8] += diagonals[8];

                if (cells[normal] == cell)
                {
                    System.arraycopy(diagonals, 0, stands, at, 6);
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

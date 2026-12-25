package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.HashMap;
import java.util.Map;

/**
 * The welding of the vertices of a mesh that stand at one position, shared by every hull of a mesh (a BOBJ model, a recorded block, item or structure). The position of a vertex is
 * rounded to a ten thousandth of a block and packed into one {@code long}, so no object is made for a vertex: a structure has hundreds of thousands of them. The three coordinates take 21
 * bits each (a range of about 209 blocks, which wraps beyond it: two vertices would have to be a whole multiple of that apart on all three axes to be taken as one). No graphics context
 * is needed.
 */
public final class OutlineWeld
{
    private static final float SCALE = 10000F;
    private static final int BITS = 21;
    private static final long MASK = (1L << BITS) - 1L;

    private OutlineWeld()
    {}

    /** @return the position of a vertex, rounded and packed, so the vertices at one corner have the same key */
    public static long key(float[] positions, int vertex)
    {
        long x = (long) Math.round(positions[vertex * 3] * SCALE) & MASK;
        long y = (long) Math.round(positions[vertex * 3 + 1] * SCALE) & MASK;
        long z = (long) Math.round(positions[vertex * 3 + 2] * SCALE) & MASK;

        return x << (BITS * 2) | y << BITS | z;
    }

    /**
     * Numbers the places the vertices stand at: the vertices at one position of one owner get one number. The owners tell apart two parts of a mesh that touch (an arm against a body).
     *
     * @param owners the owner of each vertex (a bone), or {@code null} for no owners
     * @return the number of the place of each vertex, from zero, in the order the places are found
     */
    public static int[] number(float[] positions, int[] owners, int vertices)
    {
        Map<Integer, Map<Long, Integer>> byOwner = new HashMap<>();
        int[] numbers = new int[vertices];
        int next = 0;
        int lastOwner = Integer.MIN_VALUE;
        Map<Long, Integer> places = null;

        for (int v = 0; v < vertices; v++)
        {
            int owner = owners == null ? -1 : owners[v];

            if (places == null || owner != lastOwner)
            {
                places = byOwner.computeIfAbsent(owner, (k) -> new HashMap<>());
                lastOwner = owner;
            }

            Integer found = places.putIfAbsent(key(positions, v), next);

            if (found == null)
            {
                numbers[v] = next;
                next += 1;
            }
            else
            {
                numbers[v] = found;
            }
        }

        return numbers;
    }

    /**
     * The normal of every vertex replaced by the average of the normals of the vertices at the same position, so the hull moves as one piece where the mesh has hard edges. A vertex with
     * no usable normal keeps its own.
     */
    public static float[] smooth(float[] positions, float[] normals)
    {
        float[] smooth = normals.clone();

        average(number(positions, null, positions.length / 3), smooth);

        return smooth;
    }

    /**
     * Gives the vertices of each place the average of their normals. A vertex with no usable normal keeps its own.
     *
     * @param numbers the place of each vertex (see {@link #number})
     * @param normals three floats for each vertex, changed in place
     */
    public static void average(int[] numbers, float[] normals)
    {
        int count = numbers.length;
        int places = 0;

        for (int number : numbers)
        {
            places = Math.max(places, number + 1);
        }

        float[] sums = new float[places * 3];

        for (int i = 0; i < count; i++)
        {
            sums[numbers[i] * 3] += normals[i * 3];
            sums[numbers[i] * 3 + 1] += normals[i * 3 + 1];
            sums[numbers[i] * 3 + 2] += normals[i * 3 + 2];
        }

        for (int i = 0; i < count; i++)
        {
            float x = sums[numbers[i] * 3];
            float y = sums[numbers[i] * 3 + 1];
            float z = sums[numbers[i] * 3 + 2];
            float length = (float) Math.sqrt(x * x + y * y + z * z);

            if (length > 1.0E-6F)
            {
                normals[i * 3] = x / length;
                normals[i * 3 + 1] = y / length;
                normals[i * 3 + 2] = z / length;
            }
        }
    }
}

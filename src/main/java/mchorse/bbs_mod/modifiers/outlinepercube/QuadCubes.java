package mchorse.bbs_mod.modifiers.outlinepercube;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The cubes of a mesh that is only known by its quads (what the game draws for a mob, a block or an item), whatever order they come in. Two quads are
 * of the same cube when:
 * <ul>
 * <li>they share an edge, are square to each other, and both go from it to behind the other: the edge of a box, and not the corner between a box and the one it stands on;</li>
 * <li>they share an edge at another angle: a face that is bent (the armor on a limb that bends);</li>
 * <li>they have the same corners: the overlay of a face, or the two sides of a plane (and not the faces of two cubes that touch);</li>
 * <li>they are in the thickness of a flat item, which is two faces and a strip for each pixel of its edge.</li>
 * </ul>
 * The corners have to be the same numbers, as they are for the faces of a cube the game moves with one matrix. Zero-UI.
 */
public final class QuadCubes
{
    /** The numbers of a quad: four corners. */
    public static final int QUAD = 12;

    /** The cosine under which two faces are square to each other, and how far from 1 it has to be for them not to be on one plane. */
    private static final float SQUARE = 0.01F;
    private static final float FLAT = 3.0E-7F;
    /** The thickness of a flat item by its side, and the most quads a mesh can have to look for one. */
    private static final float ITEM_THICKNESS = 0.1F;
    private static final int ITEM_QUADS = 1024;

    private final int count;
    /** The corners of the quads, their centers and their normals (0 for a quad with no area). */
    private final float[] corners;
    private final float[] centers;
    private final float[] normals;
    /** The quads joined so far: the parent of each one, and how many a parent has. */
    private final int[] parents;
    private final int[] sizes;
    /** The pairs of quads that are square to each other at an edge, and to which side: two numbers for each pair, the second one with the side in its sign. */
    private int[] pairs = new int[256];
    private int pairCount;
    private int behind;
    private int[] cubes;
    private final List<Box> boxes = new ArrayList<>();

    /** The box of a cube: its center and its three half sides, as vectors (one of them is 0 for a plane). */
    public static final class Box
    {
        final Vector3f center = new Vector3f();
        final Vector3f[] sides = {new Vector3f(), new Vector3f(), new Vector3f()};
    }

    /**
     * @param corners the corners of the quads, {@link #QUAD} numbers for each
     * @param facing  1 when every face of the mesh is known to look out of its cube, -1 when they look into it (a mesh that is mirrored), and 0 when it is not known: the side most of them look to is taken
     */
    public QuadCubes(float[] corners, int count, int facing)
    {
        this.corners = corners;
        this.count = count;
        this.centers = new float[count * 3];
        this.normals = new float[count * 3];
        this.parents = new int[count];
        this.sizes = new int[count];

        this.measure();
        this.joinByEdges();
        this.joinSquare(facing);
        this.joinCorners();

        if (count <= ITEM_QUADS)
        {
            this.joinFlatItem();
        }

        this.number();
    }

    /** @return the cube of every quad, from 0, or -1 for a quad with no area (the sides of a cube that is flat), which draws nothing */
    public int[] cubes()
    {
        return this.cubes;
    }

    /** @return the box of each cube */
    public List<Box> boxes()
    {
        return this.boxes;
    }

    private void measure()
    {
        for (int quad = 0; quad < this.count; quad++)
        {
            int at = quad * QUAD;
            float ax = this.corners[at + 6] - this.corners[at];
            float ay = this.corners[at + 7] - this.corners[at + 1];
            float az = this.corners[at + 8] - this.corners[at + 2];
            float bx = this.corners[at + 9] - this.corners[at + 3];
            float by = this.corners[at + 10] - this.corners[at + 4];
            float bz = this.corners[at + 11] - this.corners[at + 5];
            float x = ay * bz - az * by;
            float y = az * bx - ax * bz;
            float z = ax * by - ay * bx;
            float length = (float) Math.sqrt(x * x + y * y + z * z);
            float scale = length > 1.0E-12F ? 1F / length : 0F;

            this.normals[quad * 3] = x * scale;
            this.normals[quad * 3 + 1] = y * scale;
            this.normals[quad * 3 + 2] = z * scale;
            this.parents[quad] = quad;
            this.sizes[quad] = 1;

            for (int axis = 0; axis < 3; axis++)
            {
                this.centers[quad * 3 + axis] = (this.corners[at + axis] + this.corners[at + 3 + axis] + this.corners[at + 6 + axis] + this.corners[at + 9 + axis]) / 4F;
            }
        }
    }

    private int root(int quad)
    {
        while (this.parents[quad] != quad)
        {
            this.parents[quad] = this.parents[this.parents[quad]];
            quad = this.parents[quad];
        }

        return quad;
    }

    private void join(int a, int b)
    {
        int from = this.root(a);
        int to = this.root(b);

        if (from != to)
        {
            this.parents[from] = to;
            this.sizes[to] += this.sizes[from];
        }
    }

    private static long mix(long value)
    {
        value = (value ^ value >>> 32) * 0xD6E8FEB86659FD93L;
        value = (value ^ value >>> 32) * 0xD6E8FEB86659FD93L;

        return value ^ value >>> 32;
    }

    /** @return a number that says which point a corner is: 0 and -0 are the same one */
    private long corner(int at)
    {
        long x = Float.floatToRawIntBits(this.corners[at] + 0F);
        long y = Float.floatToRawIntBits(this.corners[at + 1] + 0F);
        long z = Float.floatToRawIntBits(this.corners[at + 2] + 0F);

        return mix(mix(x << 32 ^ y & 0xFFFFFFFFL) + z);
    }

    /** Compares the quads that share an edge, two by two. */
    private void joinByEdges()
    {
        int size = Integer.highestOneBit(Math.max(this.count * 4, 8)) * 4;
        long[] keys = new long[size];
        int[] heads = new int[size];
        int[] next = new int[this.count * 4];
        long[] points = new long[4];

        Arrays.fill(heads, -1);

        for (int quad = 0; quad < this.count; quad++)
        {
            if (this.isEmpty(quad))
            {
                continue;
            }

            for (int i = 0; i < 4; i++)
            {
                points[i] = this.corner(quad * QUAD + i * 3);
            }

            for (int i = 0; i < 4; i++)
            {
                long a = points[i];
                long b = points[(i + 1) % 4];

                if (a == b)
                {
                    continue;
                }

                long key = mix(Math.min(a, b) * 31L + Math.max(a, b));
                int slot = (int) key & size - 1;

                while (heads[slot] >= 0 && keys[slot] != key)
                {
                    slot = slot + 1 & size - 1;
                }

                for (int other = heads[slot]; other >= 0; other = next[other])
                {
                    if (other / 4 != quad)
                    {
                        this.compare(quad, other / 4, i);
                    }
                }

                keys[slot] = key;
                next[quad * 4 + i] = heads[slot];
                heads[slot] = quad * 4 + i;
            }
        }
    }

    private boolean isEmpty(int quad)
    {
        return this.normals[quad * 3] == 0F && this.normals[quad * 3 + 1] == 0F && this.normals[quad * 3 + 2] == 0F;
    }

    /** @param edge the edge of {@code a} that both share */
    private void compare(int a, int b, int edge)
    {
        int first = a * QUAD + edge * 3;
        int second = a * QUAD + (edge + 1) % 4 * 3;
        float angle = 0F;
        float aside = 0F;
        float bside = 0F;
        float apart = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float middle = (this.corners[first + axis] + this.corners[second + axis]) / 2F;
            float an = this.normals[a * 3 + axis];
            float bn = this.normals[b * 3 + axis];
            float ad = this.centers[a * 3 + axis] - middle;
            float bd = this.centers[b * 3 + axis] - middle;

            angle += an * bn;
            aside += ad * bn;
            bside += bd * an;
            apart += ad * bd;
        }

        if (Math.abs(angle) < SQUARE)
        {
            if (aside < 0F == bside < 0F)
            {
                this.pair(a, b, aside < 0F);
            }
        }
        else if (Math.abs(angle) < 1F - FLAT && apart < 0F)
        {
            this.join(a, b);
        }
    }

    private void pair(int a, int b, boolean behind)
    {
        if (this.pairCount * 2 == this.pairs.length)
        {
            this.pairs = Arrays.copyOf(this.pairs, this.pairs.length * 2);
        }

        this.pairs[this.pairCount * 2] = a;
        this.pairs[this.pairCount * 2 + 1] = behind ? b : ~b;
        this.pairCount += 1;
        this.behind += behind ? 1 : -1;
    }

    private void joinSquare(int facing)
    {
        /* A mesh that was mirrored looks into its cubes: a box has twelve edges and there are few corners between two of them, so the side with the most pairs is the one of the edges */
        boolean side = facing == 0 ? this.behind >= 0 : facing > 0;
        boolean[] joined = new boolean[this.count];

        for (int i = 0; i < this.pairCount; i++)
        {
            int b = this.pairs[i * 2 + 1];

            if (b >= 0 == side)
            {
                int other = b >= 0 ? b : ~b;

                this.join(this.pairs[i * 2], other);
                joined[this.pairs[i * 2]] = true;
                joined[other] = true;
            }
        }

        if (facing != 0)
        {
            return;
        }

        /* A cube that is mirrored among others that are not: none of its faces has found another one */
        for (int i = 0; i < this.pairCount; i++)
        {
            int a = this.pairs[i * 2];
            int b = this.pairs[i * 2 + 1];
            int other = b >= 0 ? b : ~b;

            if (b >= 0 != side && !joined[a] && !joined[other])
            {
                this.join(a, other);
            }
        }
    }

    /** Joins the quads with the same four corners: the ones that look to the same side, and the ones that look to opposite sides when neither is a face of a cube already. */
    private void joinCorners()
    {
        int size = Integer.highestOneBit(Math.max(this.count, 8)) * 4;
        long[] keys = new long[size];
        int[] quads = new int[size];
        int[] next = new int[this.count];

        Arrays.fill(quads, -1);

        for (int quad = 0; quad < this.count; quad++)
        {
            if (this.isEmpty(quad))
            {
                continue;
            }

            /* The sum does not depend on the corner they begin at, nor on the way they go around */
            long key = mix(this.corner(quad * QUAD) + this.corner(quad * QUAD + 3) + this.corner(quad * QUAD + 6) + this.corner(quad * QUAD + 9));
            int slot = (int) key & size - 1;

            while (quads[slot] >= 0 && keys[slot] != key)
            {
                slot = slot + 1 & size - 1;
            }

            for (int other = quads[slot]; other >= 0; other = next[other])
            {
                float angle = 0F;

                for (int axis = 0; axis < 3; axis++)
                {
                    angle += this.normals[quad * 3 + axis] * this.normals[other * 3 + axis];
                }

                if (angle > 0F || this.sizes[this.root(quad)] <= 2 && this.sizes[this.root(other)] <= 2)
                {
                    this.join(quad, other);
                }
            }

            keys[slot] = key;
            next[quad] = quads[slot];
            quads[slot] = quad;
        }
    }

    /** Joins the strips of the edge of a flat item, and its two faces: each of them is alone, since the strips do not reach the corners of the faces. */
    private void joinFlatItem()
    {
        for (int front = 0; front < this.count; front++)
        {
            for (int back = front + 1; back < this.count && this.sizes[this.root(front)] <= 2; back++)
            {
                /* Two at most: each layer of an item (a potion and its bottle) has its own pair of faces on the same corners */
                if (this.sizes[this.root(back)] <= 2 && this.root(front) != this.root(back) && this.isBackOf(front, back))
                {
                    this.joinBetween(front, back);
                }
            }
        }
    }

    /** @return whether a quad is another one moved a little along its normal */
    private boolean isBackOf(int front, int back)
    {
        float along = 0F;
        float distance = 0F;
        float angle = 0F;
        float frontSize = 0F;
        float backSize = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float moved = this.centers[back * 3 + axis] - this.centers[front * 3 + axis];
            float a = this.corners[front * QUAD + 6 + axis] - this.corners[front * QUAD + axis];
            float b = this.corners[back * QUAD + 6 + axis] - this.corners[back * QUAD + axis];

            along += moved * this.normals[front * 3 + axis];
            distance += moved * moved;
            angle += this.normals[front * 3 + axis] * this.normals[back * 3 + axis];
            frontSize += a * a;
            backSize += b * b;
        }

        return angle < -0.999F && distance > 0F && distance < frontSize * ITEM_THICKNESS * ITEM_THICKNESS && along * along > distance * 0.99F
            && Math.abs(frontSize - backSize) < frontSize * 0.01F;
    }

    private void joinBetween(int front, int back)
    {
        this.join(front, back);

        for (int quad = 0; quad < this.count; quad++)
        {
            boolean inside = true;

            for (int i = 0; i < 4 && inside; i++)
            {
                inside = this.isBetween(front, back, quad * QUAD + i * 3);
            }

            if (inside)
            {
                this.join(quad, front);
            }
        }
    }

    /** @return whether a point is in the box that two parallel quads make */
    private boolean isBetween(int front, int back, int point)
    {
        int at = front * QUAD;
        float u = 0F;
        float v = 0F;
        float w = 0F;
        float uu = 0F;
        float vv = 0F;
        float ww = 0F;

        for (int axis = 0; axis < 3; axis++)
        {
            float offset = this.corners[point + axis] - this.corners[at + axis];
            float a = this.corners[at + 3 + axis] - this.corners[at + axis];
            float b = this.corners[at + 9 + axis] - this.corners[at + axis];
            float c = this.centers[back * 3 + axis] - this.centers[front * 3 + axis];

            u += offset * a;
            v += offset * b;
            w += offset * c;
            uu += a * a;
            vv += b * b;
            ww += c * c;
        }

        return u > -0.01F * uu && u < 1.01F * uu && v > -0.01F * vv && v < 1.01F * vv && w > -0.05F * ww && w < 1.05F * ww;
    }

    /** Numbers the cubes and measures their boxes. */
    private void number()
    {
        int[] numbers = new int[this.count];
        int[] firsts = new int[this.count];

        this.cubes = new int[this.count];
        Arrays.fill(numbers, -1);

        for (int quad = 0; quad < this.count; quad++)
        {
            if (this.isEmpty(quad))
            {
                this.cubes[quad] = -1;

                continue;
            }

            int root = this.root(quad);

            if (numbers[root] < 0)
            {
                numbers[root] = this.boxes.size();
                firsts[this.boxes.size()] = quad;
                this.boxes.add(new Box());
            }

            this.cubes[quad] = numbers[root];
        }

        float[] low = new float[this.boxes.size() * 3];
        float[] high = new float[this.boxes.size() * 3];
        float[] axes = new float[this.boxes.size() * 9];

        Arrays.fill(low, Float.MAX_VALUE);
        Arrays.fill(high, -Float.MAX_VALUE);

        for (int cube = 0; cube < this.boxes.size(); cube++)
        {
            this.axesOf(firsts[cube], axes, cube * 9);
        }

        for (int quad = 0; quad < this.count; quad++)
        {
            int cube = this.cubes[quad];

            if (cube < 0)
            {
                continue;
            }

            for (int i = 0; i < 4; i++)
            {
                int at = quad * QUAD + i * 3;

                for (int axis = 0; axis < 3; axis++)
                {
                    int a = cube * 9 + axis * 3;
                    float value = this.corners[at] * axes[a] + this.corners[at + 1] * axes[a + 1] + this.corners[at + 2] * axes[a + 2];

                    low[cube * 3 + axis] = Math.min(low[cube * 3 + axis], value);
                    high[cube * 3 + axis] = Math.max(high[cube * 3 + axis], value);
                }
            }
        }

        for (int cube = 0; cube < this.boxes.size(); cube++)
        {
            Box box = this.boxes.get(cube);

            for (int axis = 0; axis < 3; axis++)
            {
                int a = cube * 9 + axis * 3;
                float half = (high[cube * 3 + axis] - low[cube * 3 + axis]) / 2F;

                box.sides[axis].set(axes[a], axes[a + 1], axes[a + 2]).mul(half);
                box.center.add(new Vector3f(axes[a], axes[a + 1], axes[a + 2]).mul(low[cube * 3 + axis] + half));
            }
        }
    }

    /** Writes the axes of the box a quad is a face of: an edge, what is square to it on the quad, and the normal. */
    private void axesOf(int quad, float[] axes, int at)
    {
        int corner = quad * QUAD;
        Vector3f normal = new Vector3f(this.normals[quad * 3], this.normals[quad * 3 + 1], this.normals[quad * 3 + 2]);
        Vector3f edge = new Vector3f(this.corners[corner + 3] - this.corners[corner], this.corners[corner + 4] - this.corners[corner + 1], this.corners[corner + 5] - this.corners[corner + 2]);

        /* A triangle written as a quad can begin with an edge of no length */
        if (edge.lengthSquared() < 1.0E-12F)
        {
            edge.set(this.corners[corner + 6] - this.corners[corner + 3], this.corners[corner + 7] - this.corners[corner + 4], this.corners[corner + 8] - this.corners[corner + 5]);
        }

        edge.normalize();

        Vector3f side = new Vector3f(normal).cross(edge);

        for (int axis = 0; axis < 3; axis++)
        {
            axes[at + axis] = edge.get(axis);
            axes[at + 3 + axis] = side.get(axis);
            axes[at + 6 + axis] = normal.get(axis);
        }
    }
}

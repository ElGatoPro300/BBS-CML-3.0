package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The triangles a skinned mesh is drawn with once its big faces are cut, each vertex as a mix of the ones of the file: whatever a vertex has (its place, its
 * texture, its opacity) is mixed alike. A mesh with nothing cut is one of these too. It says nothing of the pose, so it serves for all of them. Zero-UI.
 */
public final class SkinnedCut
{
    /** The vertices of the file each vertex is a mix of, at most. */
    static final int CORNERS = 4;
    /** The bones that can move a vertex of the file. */
    static final int SLOTS = 4;
    /** Parts of a weight that are told apart. */
    private static final float ALIKE = 10000F;
    /** Parts of a unit a place at rest is rounded to: a power of 2, so what is in texels is not changed. */
    private static final double GRID = 1 << 20;

    /** The places a bone moves, and how much of each one is its. */
    record Pull(int[] places, float[] weights)
    {}

    /**
     * The bones the vertices go with, as the file says it.
     *
     * @param bones   {@link #SLOTS} for each vertex
     * @param weights the same; 0 for the ones that are not used
     */
    public record Pulls(int[] bones, float[] weights)
    {}

    /**
     * Some points, each one a mix of vertices of the file.
     *
     * @param corners {@link #CORNERS} for each point
     * @param shares  how much of each one, 0 for the ones that are not used
     */
    record Mix(int[] corners, float[] shares)
    {
        int size()
        {
            return this.corners.length / CORNERS;
        }

        float at(float[] values, int size, int point, int axis)
        {
            int first = point * CORNERS;

            /* A vertex of the file is the one it was to the last bit */
            if (this.shares[first] == 1F)
            {
                return values[this.corners[first] * size + axis];
            }

            float value = 0F;

            for (int i = first; i < first + CORNERS; i++)
            {
                value += values[this.corners[i] * size + axis] * this.shares[i];
            }

            return value;
        }

        Vector3f at(float[] values, int point, Vector3f out)
        {
            return out.set(this.at(values, 3, point, 0), this.at(values, 3, point, 1), this.at(values, 3, point, 2));
        }

        float[] write(float[] values, int size)
        {
            float[] mixed = new float[this.size() * size];

            for (int i = 0; i < mixed.length; i++)
            {
                mixed[i] = this.at(values, size, i / size, i % size);
            }

            return mixed;
        }
    }

    private final Mix vertices;
    /** What a deform moves: the vertices at one place that go with the same bones are one. */
    private final Mix places;
    private final int[] vertexPlaces;
    private final Pull[] pulls;
    /** The vertices of one place that are lit alike have the same number. */
    private final int[] lits;
    private final int litCount;
    /** The first triangle made of each one of the file, and the end of the last one. */
    private final int[] firsts;
    /** What is drawn or left out as one: the middle of each block, a triangle of the file it is on, and the block of each triangle. */
    private final Mix blocks;
    private final int[] blockTriangles;
    private final int[] triangleBlocks;

    static Vector3f get(float[] values, int i, Vector3f out)
    {
        return out.set(values[i * 3], values[i * 3 + 1], values[i * 3 + 2]);
    }

    private static void put(Vector3f value, float[] out, int i)
    {
        out[i * 3] = value.x;
        out[i * 3 + 1] = value.y;
        out[i * 3 + 2] = value.z;
    }

    /** Which way a triangle looks, as long as twice its area. */
    static Vector3f facing(float[] positions, int triangle, Vector3f out)
    {
        int at = triangle * 9;
        float ax = positions[at + 3] - positions[at];
        float ay = positions[at + 4] - positions[at + 1];
        float az = positions[at + 5] - positions[at + 2];
        float bx = positions[at + 6] - positions[at];
        float by = positions[at + 7] - positions[at + 1];
        float bz = positions[at + 8] - positions[at + 2];

        return out.set(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx);
    }

    SkinnedCut(Mix vertices, Mix places, int[] vertexPlaces, Pull[] pulls, int[] lits, int litCount, int[] firsts, Mix blocks, int[] blockTriangles, int[] triangleBlocks)
    {
        this.vertices = vertices;
        this.places = places;
        this.vertexPlaces = vertexPlaces;
        this.pulls = pulls;
        this.lits = lits;
        this.litCount = litCount;
        this.firsts = firsts;
        this.blocks = blocks;
        this.blockTriangles = blockTriangles;
        this.triangleBlocks = triangleBlocks;
    }

    /** How many vertices there are, three for each triangle. */
    public int count()
    {
        return this.vertices.size();
    }

    /** @return the first triangle that was made of one of the file; the ones after it, up to the first one of the next, are its too */
    public int first(int triangle)
    {
        return this.firsts[triangle];
    }

    /**
     * @param size how many values each vertex of the file has
     * @return as many for each vertex there is now
     */
    public float[] mix(float[] values, int size)
    {
        return this.vertices.write(values, size);
    }

    /**
     * @param rest three for each vertex of the file
     * @return three for each vertex there is now, the very same ones for all that are at one place: who welds them rounds them, and would not find them again
     */
    public float[] mixPlaces(float[] rest)
    {
        float[] places = this.places.write(rest, 3);
        float[] mixed = new float[this.count() * 3];

        for (int i = 0; i < mixed.length; i++)
        {
            mixed[i] = (float) (Math.rint(places[this.vertexPlaces[i / 3] * 3 + i % 3] * GRID) / GRID);
        }

        return mixed;
    }

    /** @return the vertex of the file each vertex is the most of, for what cannot be mixed */
    public int[] nearest()
    {
        int[] nearest = new int[this.count()];

        for (int i = 0; i < nearest.length; i++)
        {
            int best = i * CORNERS;

            for (int corner = best + 1; corner < (i + 1) * CORNERS; corner++)
            {
                best = this.vertices.shares[corner] > this.vertices.shares[best] ? corner : best;
            }

            nearest[i] = this.vertices.corners[best];
        }

        return nearest;
    }

    /**
     * The bones each vertex goes with, the ones that pull it the most first. Two vertices at one place have the same ones in the same order, whichever faces they are of.
     *
     * @param bones   the ones of the file
     * @param weights the same
     */
    public Pulls pulls(int[] bones, float[] weights)
    {
        int[] mixedBones = new int[this.count() * SLOTS];
        float[] mixedWeights = new float[mixedBones.length];

        for (int i = 0; i < this.count(); i++)
        {
            int first = i * CORNERS;

            if (this.vertices.shares[first] == 1F)
            {
                System.arraycopy(bones, this.vertices.corners[first] * SLOTS, mixedBones, i * SLOTS, SLOTS);
                System.arraycopy(weights, this.vertices.corners[first] * SLOTS, mixedWeights, i * SLOTS, SLOTS);

                continue;
            }

            Map<Integer, Float> pulls = new TreeMap<>();

            for (int corner = first; corner < first + CORNERS; corner++)
            {
                for (int slot = this.vertices.corners[corner] * SLOTS; slot < (this.vertices.corners[corner] + 1) * SLOTS; slot++)
                {
                    if (weights[slot] > 0F && this.vertices.shares[corner] > 0F)
                    {
                        pulls.merge(bones[slot], weights[slot] * this.vertices.shares[corner], Float::sum);
                    }
                }
            }

            int at = i * SLOTS;

            Arrays.fill(mixedBones, at, at + SLOTS, -1);

            /* Rounded, as two that pull the same are told apart by their number and not by the last bit of a sum */
            for (Map.Entry<Integer, Float> pull : pulls.entrySet().stream().sorted(Comparator.comparingInt((each) -> -Math.round(each.getValue() * ALIKE))).limit(SLOTS).toList())
            {
                mixedBones[at] = pull.getKey();
                mixedWeights[at] = Math.round(pull.getValue() * ALIKE) / ALIKE;
                at += 1;
            }
        }

        return new Pulls(mixedBones, mixedWeights);
    }

    Mix places()
    {
        return this.places;
    }

    int[] vertexPlaces()
    {
        return this.vertexPlaces;
    }

    Pull[] pulls()
    {
        return this.pulls;
    }

    int[] lits()
    {
        return this.lits;
    }

    int litCount()
    {
        return this.litCount;
    }

    /**
     * Moves the vertices with every bone that has something to do with them.
     *
     * @param rest      the ones of the file with no pose
     * @param scales    for each bone, how big a unit of the file is in blocks with no pose
     * @param posed     the ones of the file as the bones pose them
     * @param positions the ones there are now, posed. They are changed in place
     */
    void move(BoneDeform[] deforms, float[] rest, float[] scales, float[] posed, float[] positions)
    {
        float[] moved = new float[this.places.size() * 3];
        Vector3f point = new Vector3f();

        for (int bone = 0; bone < Math.min(deforms.length, this.pulls.length); bone++)
        {
            BoneDeform deform = deforms[bone];
            Pull pull = this.pulls[bone];

            if (deform == null || !deform.moves() || pull.places.length == 0)
            {
                continue;
            }

            float[] points = new float[pull.places.length * 3];
            float[] rests = new float[points.length];

            for (int i = 0; i < pull.places.length; i++)
            {
                put(this.places.at(posed, pull.places[i], point), points, i);
                put(this.places.at(rest, pull.places[i], point).mul(scales[bone]), rests, i);
            }

            float[] there = GeometryDriver.move(deform.body().bone(), points, rests, deform);

            for (int i = 0; i < pull.places.length; i++)
            {
                for (int axis = 0; axis < 3; axis++)
                {
                    moved[pull.places[i] * 3 + axis] += (there[i * 3 + axis] - points[i * 3 + axis]) * pull.weights[i];
                }
            }
        }

        for (int i = 0; i < positions.length; i++)
        {
            positions[i] += moved[this.vertexPlaces[i / 3] * 3 + i % 3];
        }
    }

    /** Turns each normal as the triangles around it that are lit alike do, the bigger ones more. */
    void turn(float[] before, float[] after, float[] normals)
    {
        float[] from = new float[this.litCount * 3];
        float[] to = new float[this.litCount * 3];
        Vector3f facing = new Vector3f();

        for (int triangle = 0; triangle < this.lits.length / 3; triangle++)
        {
            this.gather(from, triangle, facing(before, triangle, facing));
            this.gather(to, triangle, facing(after, triangle, facing));
        }

        Quaternionf[] turns = new Quaternionf[this.litCount];
        Vector3f was = new Vector3f();
        Vector3f is = new Vector3f();

        for (int lit = 0; lit < this.litCount; lit++)
        {
            get(from, lit, was).normalize();
            get(to, lit, is).normalize();
            turns[lit] = was.isFinite() && is.isFinite() ? new Quaternionf().rotationTo(was, is) : new Quaternionf();
        }

        for (int i = 0; i < this.lits.length; i++)
        {
            put(turns[this.lits[i]].transform(get(normals, i, was)), normals, i);
        }
    }

    private void gather(float[] all, int triangle, Vector3f facing)
    {
        for (int corner = triangle * 3; corner < triangle * 3 + 3; corner++)
        {
            int at = this.lits[corner] * 3;

            all[at] += facing.x;
            all[at + 1] += facing.y;
            all[at + 2] += facing.z;
        }
    }

    /**
     * @param choosing the deforms of each bone that leave blocks out
     * @param shapes   what the matrices of the bones have already of a geometry modifier; it can be {@code null}
     * @param rest     the vertices of the file with no pose, and the bones and the weights they have
     * @param posed    the same as the bones pose them
     * @param found    gets the block each triangle is of, as it is posed; {@code null} for one that is never left out
     * @return whether each triangle is drawn
     */
    boolean[] kept(List<List<MeshDeform>> choosing, BoneDeform[] deforms, Matrix4f[] shapes, float[] scales, float[] rest, int[] bones, float[] weights, float[] posed, GeometryBlock[] found)
    {
        boolean[] chosen = new boolean[this.blocks.size()];
        boolean[] kept = new boolean[this.triangleBlocks.length];
        GeometryBlock[] blocks = new GeometryBlock[chosen.length];

        Arrays.fill(chosen, true);

        for (int i = 0; i < chosen.length; i++)
        {
            int bone = this.strongest(i, bones, weights);

            if (bone < 0 || bone >= deforms.length || choosing.get(bone).isEmpty())
            {
                continue;
            }

            BoneDeform deform = deforms[bone];
            Vector3f centre = this.blocks.at(posed, i, new Vector3f());
            Vector3f normal = facing(posed, this.blockTriangles[i], new Vector3f());
            Vector3f restNormal = facing(rest, this.blockTriangles[i], new Vector3f()).normalize();
            Matrix4f back = shapes == null || shapes[bone] == null ? null : new Matrix4f(shapes[bone]).invert();

            if (back != null && back.isFinite())
            {
                /* The deforms want it where it was before the matrix of the bone took it further */
                back.transformPosition(centre);
                back.normal(new Matrix3f()).transform(normal);
            }

            normal.normalize();

            GeometryBlock.Rest still = new GeometryBlock.Rest(this.blocks.at(rest, i, new Vector3f()).mul(scales[bone]), restNormal.isFinite() ? restNormal : restNormal.zero());
            GeometryBlock block = new GeometryBlock(deform.body().bone(), 0, i, 0, 0, centre, normal.isFinite() ? normal : normal.zero(), still);

            /* What is stuck to the mesh looks for it where it is drawn */
            blocks[i] = new GeometryBlock(block.bone(), 0, i, 0, 0, this.blocks.at(posed, i, new Vector3f()), facing(posed, this.blockTriangles[i], new Vector3f()).normalize(), still);

            chosen[i] = choosing.get(bone).stream().allMatch((each) -> each.keeps(block, deform));
        }

        for (int i = 0; i < kept.length; i++)
        {
            kept[i] = chosen[this.triangleBlocks[i]];
            found[i] = blocks[this.triangleBlocks[i]];
        }

        return kept;
    }

    /**
     * @param rest   the vertices of the file with no pose
     * @param scale  how big a unit of it is in blocks
     * @param toBody from there to the body its bone is
     * @return a block where it is on that body
     */
    GeometryBlock block(int i, float[] rest, float scale, Matrix4f toBody)
    {
        Vector3f place = this.blocks.at(rest, i, new Vector3f()).mul(scale);
        Vector3f normal = facing(rest, this.blockTriangles[i], new Vector3f()).normalize();

        normal = normal.isFinite() ? normal : normal.zero();

        return new GeometryBlock("", 0, i, 0, 0, toBody.transformPosition(place, new Vector3f()), toBody.transformDirection(normal, new Vector3f()), new GeometryBlock.Rest(place, normal));
    }

    int blockCount()
    {
        return this.blocks.size();
    }

    /** @param triangle one of the ones there are now */
    int blockOf(int triangle)
    {
        return this.triangleBlocks[triangle];
    }

    Mix vertices()
    {
        return this.vertices;
    }

    /** @return the bone that moves the middle of a block the most, or -1 */
    int strongest(int block, int[] bones, float[] weights)
    {
        int first = block * CORNERS;
        int strongest = -1;
        float most = 0F;

        for (int corner = first; corner < first + CORNERS; corner++)
        {
            for (int slot = this.blocks.corners[corner] * SLOTS; slot < (this.blocks.corners[corner] + 1) * SLOTS; slot++)
            {
                if (bones[slot] < 0 || !(weights[slot] > 0F) || bones[slot] == strongest || this.blocks.shares[corner] == 0F)
                {
                    continue;
                }

                float all = 0F;

                for (int other = first; other < first + CORNERS; other++)
                {
                    for (int i = 0; i < SLOTS; i++)
                    {
                        int each = this.blocks.corners[other] * SLOTS + i;

                        all += bones[each] == bones[slot] && weights[each] > 0F ? weights[each] * this.blocks.shares[other] : 0F;
                    }
                }

                if (all > most)
                {
                    most = all;
                    strongest = bones[slot];
                }
            }
        }

        return strongest;
    }
}

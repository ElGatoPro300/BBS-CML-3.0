package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The triangles of a skinned model, whose points go with several bones at once. They are moved after the bones posed them, and each one goes as far with each
 * bone as that bone moves it, so a joint stays closed. Nothing is cut: a mesh of few triangles bends in few steps. It is made of the mesh at rest, which it
 * keeps, and it only knows how the vertices are joined, so one is enough for every pose. Zero-UI.
 */
public final class SkinnedMesh
{
    /** The bones that can move a vertex. */
    private static final int SLOTS = 4;
    /** Parts of the size of the mesh, of a normal and of a weight that are told apart when two vertices are one. */
    private static final float SAME_PLACE = 100000F;
    private static final float SAME_NORMAL = 1000F;
    /** How far the fourth corner of a parallelogram may be, in parts of its diagonal. */
    private static final float STRAIGHT = 1.0E-3F;

    /** Vertices with the same one are moved as one. */
    private record Place(int x, int y, int z, List<Integer> bones)
    {}

    private record Lit(int place, int x, int y, int z)
    {}

    /** The places a bone moves, and how much of each one is its. */
    private record Pull(int[] places, float[] weights)
    {}

    private final float[] rest;
    /** The place of each vertex, and one vertex of each place; the same for the ones that are lit alike at one place. */
    private final int[] places;
    private final int[] placeVertices;
    private final int[] lits;
    private final int litCount;
    private final Pull[] pulls;
    /** The other triangle of the same face for each one, or itself. */
    private final int[] partners;
    /** The bone that moves each triangle the most, or -1. */
    private final int[] triangleBones;

    /** @return what the mesh depends on besides its pose, or {@code null} when nothing is done to its points */
    public static GeometryKey key(BoneDeform[] deforms)
    {
        if (deforms == null)
        {
            return null;
        }

        GeometryKey key = new GeometryKey();

        for (int bone = 0; bone < deforms.length; bone++)
        {
            if (deforms[bone] != null)
            {
                key.add(bone).add(deforms[bone].key());
            }
        }

        return key;
    }

    private static Vector3f get(float[] values, int i, Vector3f out)
    {
        return out.set(values[i * 3], values[i * 3 + 1], values[i * 3 + 2]);
    }

    /** Which way a triangle looks, as long as twice its area. */
    private static Vector3f facing(float[] positions, int triangle, Vector3f out)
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

    /** Leaves some triangles without area, which draws nothing: the number of vertices stays the same. */
    public static void leaveOut(boolean[] kept, float[] positions)
    {
        for (int triangle = 0; triangle < kept.length; triangle++)
        {
            if (!kept[triangle])
            {
                System.arraycopy(positions, triangle * 9, positions, triangle * 9 + 3, 3);
                System.arraycopy(positions, triangle * 9, positions, triangle * 9 + 6, 3);
            }
        }
    }

    /**
     * @param positions three for each vertex at rest, and three vertices for each triangle
     * @param normals   the ones that will be turned, at rest
     * @param bones     four for each vertex; the ones without weight say nothing
     * @param weights   the same
     */
    public SkinnedMesh(float[] positions, float[] normals, int[] bones, float[] weights)
    {
        int count = positions.length / 3;
        float size = 0F;

        for (float value : positions)
        {
            size = Math.max(size, Math.abs(value));
        }

        float parts = size > 0F ? SAME_PLACE / size : 1F;
        Map<Place, Integer> places = new HashMap<>();
        Map<Lit, Integer> lits = new HashMap<>();
        int[] placeVertices = new int[count];
        int most = -1;

        /* The shape keys of a scene are written over it */
        this.rest = positions.clone();
        this.places = new int[count];
        this.lits = new int[count];

        for (int i = 0; i < count; i++)
        {
            List<Integer> pulled = new ArrayList<>(SLOTS * 2);

            for (int slot = i * SLOTS; slot < (i + 1) * SLOTS; slot++)
            {
                if (weights[slot] > 0F && bones[slot] >= 0)
                {
                    pulled.add(bones[slot]);
                    pulled.add(Math.round(weights[slot] * SAME_NORMAL));
                    most = Math.max(most, bones[slot]);
                }
            }

            Place place = new Place(Math.round(positions[i * 3] * parts), Math.round(positions[i * 3 + 1] * parts), Math.round(positions[i * 3 + 2] * parts), pulled);
            Integer known = places.putIfAbsent(place, places.size());

            this.places[i] = known == null ? places.size() - 1 : known;

            if (known == null)
            {
                placeVertices[this.places[i]] = i;
            }

            Lit lit = new Lit(this.places[i], Math.round(normals[i * 3] * SAME_NORMAL), Math.round(normals[i * 3 + 1] * SAME_NORMAL), Math.round(normals[i * 3 + 2] * SAME_NORMAL));

            known = lits.putIfAbsent(lit, lits.size());
            this.lits[i] = known == null ? lits.size() - 1 : known;
        }

        this.placeVertices = Arrays.copyOf(placeVertices, places.size());
        this.litCount = lits.size();
        this.pulls = this.pulls(bones, weights, most + 1);
        this.partners = this.partners();
        this.triangleBones = triangleBones(bones, weights, count / 3);
    }

    private Pull[] pulls(int[] bones, float[] weights, int count)
    {
        int[] sizes = new int[count];

        for (int vertex : this.placeVertices)
        {
            for (int slot = vertex * SLOTS; slot < (vertex + 1) * SLOTS; slot++)
            {
                if (weights[slot] > 0F && bones[slot] >= 0)
                {
                    sizes[bones[slot]] += 1;
                }
            }
        }

        Pull[] pulls = new Pull[count];

        for (int bone = 0; bone < count; bone++)
        {
            pulls[bone] = new Pull(new int[sizes[bone]], new float[sizes[bone]]);
        }

        for (int place = 0; place < this.placeVertices.length; place++)
        {
            int first = this.placeVertices[place] * SLOTS;
            float all = 0F;

            for (int slot = first; slot < first + SLOTS; slot++)
            {
                all += weights[slot] > 0F && bones[slot] >= 0 ? weights[slot] : 0F;
            }

            for (int slot = first; slot < first + SLOTS; slot++)
            {
                if (weights[slot] > 0F && bones[slot] >= 0)
                {
                    int bone = bones[slot];

                    sizes[bone] -= 1;
                    pulls[bone].places[sizes[bone]] = place;
                    pulls[bone].weights[sizes[bone]] = weights[slot] / all;
                }
            }
        }

        return pulls;
    }

    private static int[] triangleBones(int[] bones, float[] weights, int triangles)
    {
        int[] strongest = new int[triangles];

        for (int triangle = 0; triangle < triangles; triangle++)
        {
            float best = 0F;

            strongest[triangle] = -1;

            for (int slot = triangle * 3 * SLOTS; slot < (triangle + 1) * 3 * SLOTS; slot++)
            {
                float all = 0F;

                for (int other = triangle * 3 * SLOTS; other < (triangle + 1) * 3 * SLOTS; other++)
                {
                    all += bones[other] == bones[slot] ? weights[other] : 0F;
                }

                if (bones[slot] >= 0 && weights[slot] > 0F && all > best)
                {
                    best = all;
                    strongest[triangle] = bones[slot];
                }
            }
        }

        return strongest;
    }

    /** Two triangles are one face when they make a parallelogram with the longest side of both in the middle. */
    private int[] partners()
    {
        int[] partners = new int[this.places.length / 3];
        Map<Long, Integer> waiting = new HashMap<>();

        for (int triangle = 0; triangle < partners.length; triangle++)
        {
            int apex = this.apexOf(triangle);
            int a = this.places[triangle * 3 + (apex + 1) % 3];
            int b = this.places[triangle * 3 + (apex + 2) % 3];
            long side = (long) Math.min(a, b) << 32 | Math.max(a, b);
            Integer other = waiting.get(side);

            partners[triangle] = triangle;

            if (other != null && this.isParallelogram(triangle * 3 + apex, other * 3 + this.apexOf(other), a, b))
            {
                partners[triangle] = other;
                partners[other] = triangle;
                waiting.remove(side);
            }
            else
            {
                waiting.put(side, triangle);
            }
        }

        return partners;
    }

    /** The corner of a triangle in front of its longest side. */
    private int apexOf(int triangle)
    {
        int apex = 0;
        float longest = -1F;

        for (int corner = 0; corner < 3; corner++)
        {
            float length = get(this.rest, triangle * 3 + (corner + 1) % 3, new Vector3f()).distanceSquared(get(this.rest, triangle * 3 + (corner + 2) % 3, new Vector3f()));

            if (length > longest)
            {
                longest = length;
                apex = corner;
            }
        }

        return apex;
    }

    private boolean isParallelogram(int vertexA, int vertexB, int placeA, int placeB)
    {
        Vector3f a = get(this.rest, this.placeVertices[placeA], new Vector3f());
        Vector3f b = get(this.rest, this.placeVertices[placeB], new Vector3f());
        Vector3f apart = get(this.rest, vertexA, new Vector3f()).add(get(this.rest, vertexB, new Vector3f())).sub(a).sub(b);

        return apart.length() <= a.distance(b) * STRAIGHT;
    }

    /**
     * @param deforms   what is done to each bone, by its index; {@code null} for nothing. Their faces are the vertices as they are posed
     * @param shapes    what the matrices of the bones have already of a geometry modifier, by the index of the bone; it can be {@code null}
     * @param positions the vertices as they are posed. They are changed in place
     * @param normals   the same
     * @return the triangles that are drawn, or {@code null} when all of them are. The others are still there, see {@link #leaveOut}
     */
    public boolean[] deform(BoneDeform[] deforms, Matrix4f[] shapes, float[] positions, float[] normals)
    {
        float[] scales = new float[deforms.length];
        boolean moves = false;

        for (int bone = 0; bone < deforms.length; bone++)
        {
            scales[bone] = deforms[bone] == null ? 1F : scaleOf(deforms[bone].body().matrix());
            moves |= deforms[bone] != null && deforms[bone].moves();
        }

        boolean[] kept = this.kept(deforms, shapes, scales, positions);

        if (moves)
        {
            float[] before = positions.clone();

            this.move(deforms, scales, positions);
            this.turn(before, positions, normals);
        }

        return kept;
    }

    /**
     * How big a unit of the mesh at rest is, in blocks: some files are in centimetres. Only by powers of two, so the patterns that are measured with it do not
     * slide over a limb that grows a little.
     */
    private static float scaleOf(Matrix4f matrix)
    {
        double size = Math.cbrt(Math.abs(matrix.determinant3x3()));
        double scale = Math.pow(2D, Math.rint(Math.log(size) / Math.log(2D)));

        return scale > 0D && scale < Float.MAX_VALUE ? (float) scale : 1F;
    }

    private void move(BoneDeform[] deforms, float[] scales, float[] positions)
    {
        float[] moved = new float[this.placeVertices.length * 3];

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
                int vertex = this.placeVertices[pull.places[i]] * 3;

                for (int axis = 0; axis < 3; axis++)
                {
                    points[i * 3 + axis] = positions[vertex + axis];
                    rests[i * 3 + axis] = this.rest[vertex + axis] * scales[bone];
                }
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
            positions[i] += moved[this.places[i / 3] * 3 + i % 3];
        }
    }

    /** Turns each normal as the triangles around it that are lit alike do, the bigger ones more. */
    private void turn(float[] before, float[] after, float[] normals)
    {
        float[] from = new float[this.litCount * 3];
        float[] to = new float[this.litCount * 3];
        Vector3f facing = new Vector3f();

        for (int triangle = 0; triangle < this.partners.length; triangle++)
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
            turns[this.lits[i]].transform(get(normals, i, was));
            normals[i * 3] = was.x;
            normals[i * 3 + 1] = was.y;
            normals[i * 3 + 2] = was.z;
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

    /** @param positions the vertices before their points are moved */
    private boolean[] kept(BoneDeform[] deforms, Matrix4f[] shapes, float[] scales, float[] positions)
    {
        List<List<MeshDeform>> choosing = new ArrayList<>();

        for (BoneDeform deform : deforms)
        {
            choosing.add(GeometryDriver.meshDeforms(deform).stream().filter(MeshDeform::choosesBlocks).toList());
        }

        if (choosing.stream().allMatch(List::isEmpty))
        {
            return null;
        }

        boolean[] kept = new boolean[this.partners.length];

        Arrays.fill(kept, true);

        for (int triangle = 0; triangle < kept.length; triangle++)
        {
            int partner = this.partners[triangle];
            int bone = this.triangleBones[Math.min(triangle, partner)];

            if (partner < triangle)
            {
                kept[triangle] = kept[partner];
            }
            else if (bone >= 0 && bone < deforms.length && !choosing.get(bone).isEmpty())
            {
                GeometryBlock block = this.blockOf(triangle, partner, deforms[bone].body().bone(), shapes == null ? null : shapes[bone], scales[bone], positions);

                kept[triangle] = choosing.get(bone).stream().allMatch((each) -> each.keeps(block, deforms[bone]));
            }
        }

        return kept;
    }

    private GeometryBlock blockOf(int triangle, int partner, String bone, Matrix4f shape, float scale, float[] positions)
    {
        Vector3f centre = this.middle(positions, triangle, partner);
        Vector3f normal = facing(positions, triangle, new Vector3f());
        Vector3f restNormal = facing(this.rest, triangle, new Vector3f()).normalize();

        if (shape != null)
        {
            /* The deforms want it where it was before the matrix of the bone took it further */
            Matrix4f back = new Matrix4f(shape).invert();

            if (back.isFinite())
            {
                back.transformPosition(centre);
                back.normal(new Matrix3f()).transform(normal);
            }
        }

        normal.normalize();

        return new GeometryBlock(
            bone, 0, triangle, 0, 0, centre, normal.isFinite() ? normal : normal.zero(),
            new GeometryBlock.Rest(this.middle(this.rest, triangle, partner).mul(scale), restNormal.isFinite() ? restNormal : restNormal.zero())
        );
    }

    /** The middle of a face: the one of its diagonal when it is of two triangles. */
    private Vector3f middle(float[] positions, int triangle, int partner)
    {
        Vector3f corner = new Vector3f();

        if (partner == triangle)
        {
            Vector3f middle = new Vector3f();

            for (int i = 0; i < 3; i++)
            {
                middle.add(get(positions, triangle * 3 + i, corner));
            }

            return middle.div(3F);
        }

        int apex = this.apexOf(triangle);

        return get(positions, triangle * 3 + (apex + 1) % 3, corner).add(get(positions, triangle * 3 + (apex + 2) % 3, new Vector3f())).mul(0.5F);
    }
}

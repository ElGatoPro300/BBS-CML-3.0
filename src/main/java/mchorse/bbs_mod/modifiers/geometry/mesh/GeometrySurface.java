package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The faces of a limb as they are really drawn, for what is stuck to them. A face only has a point here and there, and is flat between them: something that worked out the same deform for more
 * points than the face has would go in and out of it. It finds the point of the faces another one is over at rest, and says where that one is now. It is read and never changed. Zero-UI.
 */
public final class GeometrySurface
{
    /** Each side of a face is looked at in as many parts, to find a triangle of it. */
    private static final int BUCKETS = 16;
    private static final float NOTHING = 1.0E-9F;

    private final GeometryKey key = new GeometryKey();
    private final List<Limb> limbs = new ArrayList<>();

    /** One of the meshes, with its way to the root of the form and back. */
    private static final class Limb
    {
        private final DeformedMesh mesh;
        private final Matrix4f toRoot;
        private final Matrix4f toFaces;
        private final List<Face> faces = new ArrayList<>();

        private Limb(DeformedMesh mesh, Matrix4f toRoot)
        {
            this.mesh = mesh;
            this.toRoot = new Matrix4f(toRoot);
            this.toFaces = new Matrix4f(toRoot).invert();

            int[] sources = mesh.sources();

            for (int first = 0; first < sources.length;)
            {
                int end = first + 1;

                while (end < sources.length && sources[end] == sources[first])
                {
                    end += 1;
                }

                Face face = new Face(mesh.rest(), first * 3, end * 3);

                if (face.normal.isFinite())
                {
                    this.faces.add(face);
                }

                first = end;
            }
        }
    }

    /** The triangles of one face, on its plane at rest. */
    private static final class Face
    {
        private final float[] rest;
        private final int first;
        private final int end;
        private final Vector3f origin;
        private final Vector3f along = new Vector3f();
        private final Vector3f across = new Vector3f();
        private final Vector3f normal = new Vector3f();
        private final Vector3f min = new Vector3f(Float.MAX_VALUE);
        private final Vector3f max = new Vector3f(-Float.MAX_VALUE);
        private float minA;
        private float minB;
        private float maxA;
        private float maxB;
        private List<List<Integer>> buckets;
        /** Used over and over: small arrays made in the loop of the points crashed Java 25 once. */
        private final float[] weights = new float[3];
        private final float[] best = new float[3];
        private final Vector3f corner = new Vector3f();

        private Face(float[] rest, int first, int end)
        {
            this.rest = rest;
            this.first = first;
            this.end = end;
            this.origin = point(rest, first, new Vector3f());

            Vector3f widest = new Vector3f();
            List<Vector3f> sides = List.of();

            for (int i = first; i < end; i += 3)
            {
                Vector3f from = point(rest, i, new Vector3f());
                Vector3f a = point(rest, i + 1, new Vector3f()).sub(from);
                Vector3f b = point(rest, i + 2, new Vector3f()).sub(from);
                Vector3f out = a.cross(b, new Vector3f());

                this.min.min(point(rest, i, from)).min(point(rest, i + 1, from)).min(point(rest, i + 2, from));
                this.max.max(point(rest, i, from)).max(point(rest, i + 1, from)).max(point(rest, i + 2, from));

                if (out.lengthSquared() > widest.lengthSquared())
                {
                    widest.set(out);
                    sides = List.of(a, b, new Vector3f(b).sub(a));
                }
            }

            this.normal.set(widest).normalize();

            /* One of the three is across the face from corner to corner, and along it the face would seem to reach over the ones beside it */
            float least = Float.MAX_VALUE;
            Vector3f best = null;

            for (Vector3f side : sides)
            {
                float size = this.measure(side);

                if (size < least)
                {
                    least = size;
                    best = side;
                }
            }

            if (best != null)
            {
                this.measure(best);
            }
        }

        /**
         * Takes a side as the way along the face.
         *
         * @return how much the rectangle around it measures then
         */
        private float measure(Vector3f side)
        {
            Vector3f corner = new Vector3f();

            this.along.set(side).normalize();
            this.normal.cross(this.along, this.across);
            this.minA = this.minB = Float.MAX_VALUE;
            this.maxA = this.maxB = -Float.MAX_VALUE;

            for (int i = this.first; i < this.end; i++)
            {
                point(this.rest, i, corner);
                this.minA = Math.min(this.minA, this.a(corner));
                this.maxA = Math.max(this.maxA, this.a(corner));
                this.minB = Math.min(this.minB, this.b(corner));
                this.maxB = Math.max(this.maxB, this.b(corner));
            }

            return (this.maxA - this.minA) * (this.maxB - this.minB);
        }

        private float a(Vector3f point)
        {
            return (point.x - this.origin.x) * this.along.x + (point.y - this.origin.y) * this.along.y + (point.z - this.origin.z) * this.along.z;
        }

        private float b(Vector3f point)
        {
            return (point.x - this.origin.x) * this.across.x + (point.y - this.origin.y) * this.across.y + (point.z - this.origin.z) * this.across.z;
        }

        /** The square of how far a point is from it, a little more behind it: two cubes side by side have a face each at the same place. */
        private float distance(Vector3f point)
        {
            float out = (point.x - this.origin.x) * this.normal.x + (point.y - this.origin.y) * this.normal.y + (point.z - this.origin.z) * this.normal.z;
            float a = this.a(point);
            float b = this.b(point);
            float asideA = a - Math.max(this.minA, Math.min(this.maxA, a));
            float asideB = b - Math.max(this.minB, Math.min(this.maxB, b));

            return (out * out + asideA * asideA + asideB * asideB) * (out < 0F ? 1.01F : 1F);
        }

        private int bucket(float value, float min, float max)
        {
            return Math.max(0, Math.min(BUCKETS - 1, (int) ((value - min) / Math.max(max - min, NOTHING) * BUCKETS)));
        }

        private void fill()
        {
            this.buckets = new ArrayList<>();

            for (int i = 0; i < BUCKETS * BUCKETS; i++)
            {
                this.buckets.add(new ArrayList<>());
            }

            Vector3f corner = new Vector3f();

            for (int i = this.first; i < this.end; i += 3)
            {
                float lowA = Float.MAX_VALUE;
                float lowB = Float.MAX_VALUE;
                float highA = -Float.MAX_VALUE;
                float highB = -Float.MAX_VALUE;

                for (int k = 0; k < 3; k++)
                {
                    point(this.rest, i + k, corner);
                    lowA = Math.min(lowA, this.a(corner));
                    lowB = Math.min(lowB, this.b(corner));
                    highA = Math.max(highA, this.a(corner));
                    highB = Math.max(highB, this.b(corner));
                }

                for (int y = this.bucket(lowB, this.minB, this.maxB); y <= this.bucket(highB, this.minB, this.maxB); y++)
                {
                    for (int x = this.bucket(lowA, this.minA, this.maxA); x <= this.bucket(highA, this.minA, this.maxA); x++)
                    {
                        this.buckets.get(y * BUCKETS + x).add(i);
                    }
                }
            }
        }

        /**
         * @param point goes to the closest one of the face
         * @param now   gets where that one is
         */
        private void find(Vector3f point, float[] positions, Vector3f now)
        {
            if (this.buckets == null)
            {
                this.fill();
            }

            float a = Math.max(this.minA, Math.min(this.maxA, this.a(point)));
            float b = Math.max(this.minB, Math.min(this.maxB, this.b(point)));
            float inside = -Float.MAX_VALUE;
            int triangle = this.first;

            Arrays.fill(this.best, 0F);
            point.set(this.origin).fma(a, this.along).fma(b, this.across);

            for (int i : this.buckets.get(this.bucket(b, this.minB, this.maxB) * BUCKETS + this.bucket(a, this.minA, this.maxA)))
            {
                float least = this.weigh(i, a, b);

                if (least > inside)
                {
                    inside = least;
                    triangle = i;
                    System.arraycopy(this.weights, 0, this.best, 0, 3);
                }
            }

            float sum = Math.max(0F, this.best[0]) + Math.max(0F, this.best[1]) + Math.max(0F, this.best[2]);

            if (sum <= 0F)
            {
                this.best[0] = 1F;
                sum = 1F;
            }

            now.zero();

            for (int k = 0; k < 3; k++)
            {
                float weight = Math.max(0F, this.best[k]) / sum;
                int at = (triangle + k) * 3;

                now.add(positions[at] * weight, positions[at + 1] * weight, positions[at + 2] * weight);
            }
        }

        /** @return the least of the three weights: from 0 up the point is inside of the triangle */
        private float weigh(int i, float a, float b)
        {
            float a0 = this.a(point(this.rest, i, this.corner));
            float b0 = this.b(this.corner);
            float a1 = this.a(point(this.rest, i + 1, this.corner));
            float b1 = this.b(this.corner);
            float a2 = this.a(point(this.rest, i + 2, this.corner));
            float b2 = this.b(this.corner);
            float area = (b1 - b2) * (a0 - a2) + (a2 - a1) * (b0 - b2);

            if (Math.abs(area) < NOTHING)
            {
                return -Float.MAX_VALUE;
            }

            this.weights[0] = ((b1 - b2) * (a - a2) + (a2 - a1) * (b - b2)) / area;
            this.weights[1] = ((b2 - b0) * (a - a2) + (a0 - a2) * (b - b2)) / area;
            this.weights[2] = 1F - this.weights[0] - this.weights[1];

            return Math.min(this.weights[0], Math.min(this.weights[1], this.weights[2]));
        }
    }

    private static Vector3f point(float[] values, int corner, Vector3f dest)
    {
        return dest.set(values[corner * 3], values[corner * 3 + 1], values[corner * 3 + 2]);
    }

    private static void put(float[] values, int at, Vector3f value)
    {
        values[at * 3] = value.x;
        values[at * 3 + 1] = value.y;
        values[at * 3 + 2] = value.z;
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

    /**
     * Adds a mesh of the limb.
     *
     * @param toRoot from the space of its faces to the root of the form, as it is posed
     * @param key    everything the mesh depends on
     */
    public void add(DeformedMesh mesh, Matrix4f toRoot, GeometryKey key)
    {
        Limb limb = new Limb(mesh, toRoot);

        if (limb.toFaces.isFinite() && !limb.faces.isEmpty())
        {
            this.limbs.add(limb);
            this.key.add(key).add(toRoot).add(mesh.corners());
        }
    }

    public boolean isEmpty()
    {
        return this.limbs.isEmpty();
    }

    GeometryKey key()
    {
        return this.key;
    }

    /**
     * @param points three for each point, in the space of the root, with nothing done to the limb. Each one goes to the closest one of the faces
     * @return where those are now
     */
    float[] follow(float[] points)
    {
        int count = points.length / 3;
        float[] now = new float[points.length];
        float[] nearest = new float[count];
        float[] there = points.clone();
        Vector3f point = new Vector3f();
        Vector3f found = new Vector3f();

        Arrays.fill(nearest, Float.MAX_VALUE);

        for (Limb limb : this.limbs)
        {
            List<Face> near = this.near(limb, points);

            for (int i = 0; i < count; i++)
            {
                limb.toFaces.transformPosition(point(points, i, point));

                Face face = null;

                for (Face each : near)
                {
                    float distance = each.distance(point);

                    if (distance < nearest[i])
                    {
                        nearest[i] = distance;
                        face = each;
                    }
                }

                if (face != null)
                {
                    face.find(point, limb.mesh.positions(), found);
                    put(there, i, limb.toRoot.transformPosition(point));
                    put(now, i, limb.toRoot.transformPosition(found));
                }
            }
        }

        System.arraycopy(there, 0, points, 0, points.length);

        return now;
    }

    /** The faces that can be the closest one to some of the points. */
    private List<Face> near(Limb limb, float[] points)
    {
        Vector3f min = new Vector3f(Float.MAX_VALUE);
        Vector3f max = new Vector3f(-Float.MAX_VALUE);
        Vector3f point = new Vector3f();

        for (int i = 0; i < points.length / 3; i++)
        {
            limb.toFaces.transformPosition(point(points, i, point));
            min.min(point);
            max.max(point);
        }

        float reach = Float.MAX_VALUE;

        for (Face face : limb.faces)
        {
            reach = Math.min(reach, apart(min, max, face.min, face.max, true));
        }

        List<Face> near = new ArrayList<>();

        for (Face face : limb.faces)
        {
            if (apart(min, max, face.min, face.max, false) <= reach)
            {
                near.add(face);
            }
        }

        return near;
    }
}

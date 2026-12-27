package mchorse.bbs_mod.modifiers.geometry.mesh;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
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
    /** How much of the rectangle around it a face fills to be that rectangle. */
    private static final float FILLED = 0.999F;

    private final GeometryKey key = new GeometryKey();
    private final List<Limb> limbs = new ArrayList<>();

    /** Something that can give only some of its faces, as all of them can be a lot. */
    @FunctionalInterface
    public interface Source
    {
        /** @return a mesh with nothing left out ({@link DeformedMesh#whole}) that has at least the faces that can be the closest ones to something in a box, or {@code null} for none */
        DeformedMesh near(Vector3f min, Vector3f max);
    }

    /**
     * One of the meshes, with its way to the root of the form and back.
     *
     * @param pattern what its holes depend on, or {@code null} when they change with the pose
     */
    private record Limb(Source source, Matrix4f toRoot, Matrix4f toFaces, GeometryKey pattern)
    {}

    /** The faces of a mesh that can be under some points. */
    private static final class Near
    {
        private final Limb limb;
        private final DeformedMesh mesh;
        private final List<Face> faces;
        /** The one the last point was over: the next one often is too, and then the others are soon known to be further. */
        private Face last;

        private Near(Limb limb, DeformedMesh mesh, List<Face> faces)
        {
            this.limb = limb;
            this.mesh = mesh;
            this.faces = faces;
        }

        private static Near of(Limb limb, float[] points)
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

            DeformedMesh mesh = limb.source.near(min, max);

            if (mesh == null)
            {
                return new Near(limb, null, List.of());
            }

            /* Where each face starts, and the end of the last one */
            int[] sources = mesh.sources();
            int[] firsts = new int[sources.length + 1];
            int count = 0;

            for (int i = 0; i < sources.length; i++)
            {
                if (i == 0 || sources[i] != sources[i - 1])
                {
                    firsts[count] = i * 3;
                    count += 1;
                }
            }

            firsts[count] = sources.length * 3;

            Reach reach = new Reach(min, max, count);

            for (int face = 0; face < count; face++)
            {
                reach.add(face, mesh.rest(), firsts[face], firsts[face + 1]);
            }

            List<Face> faces = new ArrayList<>();

            for (int face = 0; face < count; face++)
            {
                if (reach.has(face))
                {
                    faces.add(new Face(mesh.rest(), firsts[face], firsts[face + 1]));
                }
            }

            return new Near(limb, mesh, faces);
        }

        /** @return the closest face to a point, or {@code null} when none is closer than something else */
        private Face closest(Vector3f point, float nearest)
        {
            Face closest = null;

            if (this.last != null)
            {
                float distance = this.last.distance(point);

                if (distance < nearest)
                {
                    nearest = distance;
                    closest = this.last;
                }
            }

            for (Face face : this.faces)
            {
                if (face == this.last || face.isFurther(point, nearest))
                {
                    continue;
                }

                float distance = face.distance(point);

                if (distance < nearest)
                {
                    nearest = distance;
                    closest = face;
                }
            }

            this.last = closest == null ? this.last : closest;

            return closest;
        }
    }

    /** Tells the faces that can be the closest one to something in a box: no closer than all of the box is from another. */
    static final class Reach
    {
        private final Vector3f min;
        private final Vector3f max;
        private final float[] nearest;
        private float reach = Float.MAX_VALUE;

        Reach(Vector3f min, Vector3f max, int faces)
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
                low.min(point(corners, i, corner));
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
            Vector3f from = point(corners, i, new Vector3f());
            Vector3f a = point(corners, i + 1, new Vector3f()).sub(from);
            Vector3f normal = a.cross(point(corners, i + 2, new Vector3f()).sub(from)).normalize();

            return normal.isFinite();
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
        /** Two for each corner around the face, or {@code null} for a rectangle, as the ones of a cube. */
        private final float[] outline;
        /** The place on the plane of the closest point that was asked for last. */
        private float closestA;
        private float closestB;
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
            float area = 0F;

            for (int i = first; i < end; i += 3)
            {
                Vector3f from = point(rest, i, new Vector3f());
                Vector3f a = point(rest, i + 1, new Vector3f()).sub(from);
                Vector3f b = point(rest, i + 2, new Vector3f()).sub(from);
                Vector3f out = a.cross(b, new Vector3f());

                this.min.min(point(rest, i, from)).min(point(rest, i + 1, from)).min(point(rest, i + 2, from));
                this.max.max(point(rest, i, from)).max(point(rest, i + 1, from)).max(point(rest, i + 2, from));

                area += out.length() / 2F;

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

            float all = best == null ? 0F : this.measure(best);

            this.outline = area > all * FILLED ? null : this.around();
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

        /** The corners that go around all of its points, each one to the left of the one before. */
        private float[] around()
        {
            List<float[]> points = new ArrayList<>();
            Vector3f point = new Vector3f();

            for (int i = this.first; i < this.end; i++)
            {
                point(this.rest, i, point);
                points.add(new float[] {this.a(point), this.b(point)});
            }

            points.sort(Comparator.<float[]>comparingDouble((each) -> each[0]).thenComparingDouble((each) -> each[1]));

            List<float[]> around = new ArrayList<>();

            for (int way = 0; way < 2; way++)
            {
                int start = around.size();

                for (float[] each : points)
                {
                    while (around.size() - start >= 2 && turn(around.get(around.size() - 2), around.get(around.size() - 1), each) <= NOTHING)
                    {
                        around.remove(around.size() - 1);
                    }

                    around.add(each);
                }

                /* The other way begins with it */
                around.remove(around.size() - 1);
                Collections.reverse(points);
            }

            float[] outline = new float[around.size() * 2];

            for (int i = 0; i < outline.length; i++)
            {
                outline[i] = around.get(i / 2)[i % 2];
            }

            return outline;
        }

        private static float turn(float[] from, float[] to, float[] next)
        {
            return (to[0] - from[0]) * (next[1] - from[1]) - (to[1] - from[1]) * (next[0] - from[0]);
        }

        /** Finds the point of the face that is the closest one to a place on its plane. */
        private void closest(float a, float b)
        {
            this.closestA = Math.max(this.minA, Math.min(this.maxA, a));
            this.closestB = Math.max(this.minB, Math.min(this.maxB, b));

            if (this.outline == null)
            {
                return;
            }

            float nearest = Float.MAX_VALUE;
            boolean inside = true;

            for (int i = 0, last = this.outline.length - 2; i < this.outline.length; last = i, i += 2)
            {
                float fromA = this.outline[last];
                float fromB = this.outline[last + 1];
                float sideA = this.outline[i] - fromA;
                float sideB = this.outline[i + 1] - fromB;
                float part = ((a - fromA) * sideA + (b - fromB) * sideB) / Math.max(sideA * sideA + sideB * sideB, Float.MIN_NORMAL);

                part = Math.max(0F, Math.min(1F, part));
                inside &= sideA * (b - fromB) - sideB * (a - fromA) >= 0F;

                float onA = fromA + sideA * part;
                float onB = fromB + sideB * part;
                float distance = (a - onA) * (a - onA) + (b - onB) * (b - onB);

                if (distance < nearest)
                {
                    nearest = distance;
                    this.closestA = onA;
                    this.closestB = onB;
                }
            }

            if (inside)
            {
                this.closestA = a;
                this.closestB = b;
            }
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

            this.closest(a, b);

            float asideA = a - this.closestA;
            float asideB = b - this.closestB;

            return (out * out + asideA * asideA + asideB * asideB) * (out < 0F ? 1.01F : 1F);
        }

        /** Whether all of the box around it is further from a point than something else is: it is known sooner than how far it is. */
        private boolean isFurther(Vector3f point, float nearest)
        {
            float x = Math.max(0F, Math.max(this.min.x - point.x, point.x - this.max.x));
            float y = Math.max(0F, Math.max(this.min.y - point.y, point.y - this.max.y));
            float z = Math.max(0F, Math.max(this.min.z - point.z, point.z - this.max.z));

            return x * x + y * y + z * z > nearest;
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
         * @param point goes to the closest one of the face: both are always the same one, or what is stuck would be torn away
         * @param now   gets where that one is
         */
        private void find(Vector3f point, float[] positions, Vector3f now)
        {
            int triangle = this.at(point);

            point.zero();
            now.zero();

            for (int k = 0; k < 3; k++)
            {
                int at = (triangle + k) * 3;

                point.add(this.rest[at] * this.best[k], this.rest[at + 1] * this.best[k], this.rest[at + 2] * this.best[k]);
                now.add(positions[at] * this.best[k], positions[at + 1] * this.best[k], positions[at + 2] * this.best[k]);
            }
        }

        /** @return the first corner of the triangle that has the closest point of the face; {@link #best} gets how much of each of its corners that point is */
        private int at(Vector3f point)
        {
            if (this.buckets == null)
            {
                this.fill();
            }

            this.closest(this.a(point), this.b(point));

            float a = this.closestA;
            float b = this.closestB;
            float inside = -Float.MAX_VALUE;
            int triangle = this.first;

            Arrays.fill(this.best, 0F);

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

            for (int k = 0; k < 3; k++)
            {
                this.best[k] = Math.max(0F, this.best[k]) / sum;
            }

            return triangle;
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

    /** The faces that can be under something, for all that is asked about it. */
    static final class Under
    {
        private final List<Near> near;

        private Under(List<Near> near)
        {
            this.near = near;
        }

        /** @return whether the triangle under a point, which is in the space of the root, is drawn */
        boolean isDrawn(Vector3f point)
        {
            Vector3f there = new Vector3f();
            float nearest = Float.MAX_VALUE;
            boolean drawn = true;

            for (Near each : this.near)
            {
                each.limb.toFaces.transformPosition(point, there);

                Face face = each.closest(there, nearest);

                if (face != null)
                {
                    nearest = face.distance(there);
                    drawn = each.mesh.drawn() == null || each.mesh.drawn()[face.at(there) / 3];
                }
            }

            return drawn;
        }

        /**
         * @param points three for each point, in the space of the root, with nothing done to the limb. Each one goes to the closest one of the faces
         * @return where those are now
         */
        float[] follow(float[] points)
        {
            float[] now = points.clone();
            Vector3f point = new Vector3f();
            Vector3f there = new Vector3f();
            Vector3f found = new Vector3f();

            for (int i = 0; i < points.length / 3; i++)
            {
                float nearest = Float.MAX_VALUE;

                point(points, i, point);

                for (Near each : this.near)
                {
                    each.limb.toFaces.transformPosition(point, there);

                    Face face = each.closest(there, nearest);

                    if (face != null)
                    {
                        nearest = face.distance(there);
                        face.find(there, each.mesh.positions(), found);
                        put(points, i, each.limb.toRoot.transformPosition(there));
                        put(now, i, each.limb.toRoot.transformPosition(found));
                    }
                }
            }

            return now;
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
        this.add(mesh, toRoot, key, null);
    }

    /** @param pattern the one of {@link BoneDeform#pattern}, or {@code null} when it is not known */
    public void add(DeformedMesh mesh, Matrix4f toRoot, GeometryKey key, GeometryKey pattern)
    {
        if (mesh.hasFaces())
        {
            DeformedMesh[] whole = {null};

            /* Made once for all that is stuck to it */
            this.add((min, max) -> whole[0] = whole[0] == null ? mesh.whole() : whole[0], toRoot, key, pattern);
        }
    }

    /** The same for one whose key is not known: it is what the mesh itself is. */
    public void add(DeformedMesh mesh, Matrix4f toRoot)
    {
        this.add(mesh, toRoot, new GeometryKey().add(Arrays.hashCode(mesh.rest())).add(Arrays.hashCode(mesh.positions())).add(Arrays.hashCode(mesh.drawn())));
    }

    /** The same for one that is only made of what is near. */
    public void add(Source source, Matrix4f toRoot, GeometryKey key)
    {
        this.add(source, toRoot, key, null);
    }

    private void add(Source source, Matrix4f toRoot, GeometryKey key, GeometryKey pattern)
    {
        Limb limb = new Limb(source, new Matrix4f(toRoot), new Matrix4f(toRoot).invert(), pattern);

        if (limb.toFaces.isFinite())
        {
            this.limbs.add(limb);
            this.key.add(key).add(toRoot);
        }
    }

    public boolean isEmpty()
    {
        return this.limbs.isEmpty();
    }

    /** @param points three numbers for each point: all of what is asked about has to be between them, as the corners of a box are. In the space of the root */
    Under under(float[] points)
    {
        return new Under(this.limbs.stream().map((limb) -> Near.of(limb, points)).toList());
    }

    GeometryKey key()
    {
        return this.key;
    }

    /**
     * @param toRoot from the space of something to the one of the root
     * @return what the holes something there is over depend on, or {@code null} when they change with the pose
     */
    GeometryKey pattern(Matrix4f toRoot)
    {
        GeometryKey all = new GeometryKey();

        for (Limb limb : this.limbs)
        {
            if (limb.pattern() == null)
            {
                return null;
            }

            all.add(limb.pattern()).add(new Matrix4f(limb.toFaces()).mul(toRoot));
        }

        return all;
    }
}

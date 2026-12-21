package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * The cubes of a bone as triangles, cut across the zone of its joint so they can curve. The cuts are only along the axis of
 * the limb: around it every edge turns as a whole, so more cuts would not change the shape.
 */
public final class BendMesh
{
    /** How many slices the zone that curves is cut into. */
    public static final int SLICES = 12;

    private static final float EPSILON = 0.0001F;
    /** A corner this close to a cut is on it, so rounding does not leave slivers. */
    private static final float ON_PLANE = 0.00001F;

    private final Vector3f pivot;
    /** The triangles at rest, in pixels from the pivot of the bone. */
    private final float[] rest;
    private final float[] uvs;
    /** One normal per triangle, at rest. */
    private final float[] normals;
    /** Whether the winding of a triangle agrees with its normal: 1 or -1. */
    private final float[] windings;
    /** The first vertex and the number of vertices of every cube that has any. */
    private final List<int[]> pieces = new ArrayList<>();

    /** A corner of a face: its position in pixels from the pivot, and its UV. */
    private record Corner(float x, float y, float z, float u, float v)
    {
        private float get(int axis)
        {
            return axis == 0 ? this.x : axis == 1 ? this.y : this.z;
        }

        private Corner cut(Corner other, int axis, float plane)
        {
            /* Always from the same end, so two faces that share an edge get the very same point */
            if (this.get(axis) > other.get(axis))
            {
                return other.cut(this, axis, plane);
            }

            float factor = (plane - this.get(axis)) / (other.get(axis) - this.get(axis));

            return new Corner(
                axis == 0 ? plane : this.x + (other.x - this.x) * factor,
                axis == 1 ? plane : this.y + (other.y - this.y) * factor,
                axis == 2 ? plane : this.z + (other.z - this.z) * factor,
                this.u + (other.u - this.u) * factor,
                this.v + (other.v - this.v) * factor
            );
        }
    }

    /** The triangles while they are gathered. */
    private static final class Triangles
    {
        private final List<Float> positions = new ArrayList<>();
        private final List<Float> uvs = new ArrayList<>();
        private final List<Float> normals = new ArrayList<>();
        private final List<Float> windings = new ArrayList<>();

        private int getVertexCount()
        {
            return this.positions.size() / 3;
        }

        private void add(List<Corner> polygon, Vector3f normal)
        {
            for (int i = 1; i < polygon.size() - 1; i++)
            {
                this.add(polygon.get(0), polygon.get(i), polygon.get(i + 1), normal);
            }
        }

        private void add(Corner a, Corner b, Corner c, Vector3f normal)
        {
            Vector3f cross = new Vector3f(b.x - a.x, b.y - a.y, b.z - a.z).cross(c.x - a.x, c.y - a.y, c.z - a.z);

            /* A triangle without area is not visible, and has no normal */
            if (cross.lengthSquared() < 1.0E-12F)
            {
                return;
            }

            for (Corner corner : List.of(a, b, c))
            {
                this.positions.add(corner.x);
                this.positions.add(corner.y);
                this.positions.add(corner.z);
                this.uvs.add(corner.u);
                this.uvs.add(corner.v);
            }

            this.normals.add(normal.x);
            this.normals.add(normal.y);
            this.normals.add(normal.z);
            this.windings.add(cross.dot(normal) < 0F ? -1F : 1F);
        }
    }

    public BendMesh(ModelGroup group, BoneBend bend)
    {
        Triangles triangles = new Triangles();
        float[] planes = getPlanes(bend);

        this.pivot = new Vector3f(group.initial.pivot);

        for (ModelCube cube : group.cubes)
        {
            int first = triangles.getVertexCount();

            this.addCube(triangles, cube, bend.axis, planes);

            int count = triangles.getVertexCount() - first;

            if (count > 0)
            {
                this.pieces.add(new int[] {first, count});
            }
        }

        this.rest = CollectionUtils.toArray(triangles.positions);
        this.uvs = CollectionUtils.toArray(triangles.uvs);
        this.normals = CollectionUtils.toArray(triangles.normals);
        this.windings = CollectionUtils.toArray(triangles.windings);
    }

    private static float[] getPlanes(BoneBend bend)
    {
        float[] planes = new float[SLICES + 1];

        for (int i = 0; i <= SLICES; i++)
        {
            planes[i] = bend.offset + bend.getSize() * (i / (float) SLICES - 0.5F);
        }

        return planes;
    }

    public int getVertexCount()
    {
        return this.rest.length / 3;
    }

    /** Two per vertex, as the faces of the cubes have them. The bend does not change them. */
    public float[] getUvs()
    {
        return this.uvs;
    }

    public List<int[]> getPieces()
    {
        return this.pieces;
    }

    /**
     * Writes the bent triangles in the space of the vertices of the model (blocks).
     *
     * @param positions three per vertex
     * @param normals three per vertex
     */
    public void deform(BendDeformer deformer, float[] positions, float[] normals)
    {
        Vector3f a = new Vector3f();
        Vector3f b = new Vector3f();
        Vector3f c = new Vector3f();
        Vector3f normal = new Vector3f();

        for (int i = 0; i < this.windings.length; i++)
        {
            int vertex = i * 9;

            deformer.apply(a.set(this.rest[vertex], this.rest[vertex + 1], this.rest[vertex + 2]));
            deformer.apply(b.set(this.rest[vertex + 3], this.rest[vertex + 4], this.rest[vertex + 5]));
            deformer.apply(c.set(this.rest[vertex + 6], this.rest[vertex + 7], this.rest[vertex + 8]));

            this.write(positions, vertex, a);
            this.write(positions, vertex + 3, b);
            this.write(positions, vertex + 6, c);

            b.sub(a);
            c.sub(a);
            b.cross(c, normal).mul(this.windings[i]);

            if (normal.lengthSquared() < 1.0E-12F)
            {
                /* The fold closed this triangle */
                normal.set(this.normals[i * 3], this.normals[i * 3 + 1], this.normals[i * 3 + 2]);
                deformer.applyNormal(a.set(this.rest[vertex], this.rest[vertex + 1], this.rest[vertex + 2]), normal);
            }

            normal.normalize();

            for (int j = 0; j < 9; j++)
            {
                normals[vertex + j] = normal.get(j % 3);
            }
        }
    }

    private void write(float[] positions, int index, Vector3f point)
    {
        positions[index] = (point.x + this.pivot.x) / 16F;
        positions[index + 1] = (point.y + this.pivot.y) / 16F;
        positions[index + 2] = (point.z + this.pivot.z) / 16F;
    }

    private void addCube(Triangles triangles, ModelCube cube, int axis, float[] planes)
    {
        /* The order of CubicCubeRenderer */
        Matrix4f matrix = new Matrix4f()
            .translate(cube.pivot)
            .rotateZ(MathUtils.toRad(cube.rotate.z))
            .rotateY(MathUtils.toRad(cube.rotate.y))
            .rotateX(MathUtils.toRad(cube.rotate.x))
            .translate(-cube.pivot.x, -cube.pivot.y, -cube.pivot.z);

        for (ModelQuad quad : cube.quads)
        {
            /* The renderers draw nothing else */
            if (quad.vertices.size() != 4)
            {
                continue;
            }

            Vector3f normal = matrix.transformDirection(new Vector3f(quad.normal));
            List<Corner> corners = new ArrayList<>();

            for (ModelVertex vertex : quad.vertices)
            {
                Vector3f point = matrix.transformPosition(new Vector3f(vertex.vertex).mul(16F)).sub(this.pivot);

                corners.add(new Corner(point.x, point.y, point.z, vertex.uv.x, vertex.uv.y));
            }

            if (isParallelogram(corners))
            {
                addFace(triangles, corners, normal, axis, planes);
            }
            else
            {
                /* A sculpted face is not flat: cut the two triangles that are drawn, not the quad */
                addFace(triangles, List.of(corners.get(0), corners.get(1), corners.get(2)), normal, axis, planes);
                addFace(triangles, List.of(corners.get(0), corners.get(2), corners.get(3)), normal, axis, planes);
            }
        }
    }

    private static boolean isParallelogram(List<Corner> corners)
    {
        Corner a = corners.get(0);
        Corner b = corners.get(1);
        Corner c = corners.get(2);
        Corner d = corners.get(3);

        return Math.abs(a.x + c.x - b.x - d.x) < EPSILON
            && Math.abs(a.y + c.y - b.y - d.y) < EPSILON
            && Math.abs(a.z + c.z - b.z - d.z) < EPSILON
            && Math.abs(a.u + c.u - b.u - d.u) < EPSILON
            && Math.abs(a.v + c.v - b.v - d.v) < EPSILON;
    }

    private static void addFace(Triangles triangles, List<Corner> face, Vector3f normal, int axis, float[] planes)
    {
        List<Corner> remaining = face;

        for (float plane : planes)
        {
            List<Corner> below = new ArrayList<>();
            List<Corner> above = new ArrayList<>();

            split(remaining, axis, plane, below, above);
            triangles.add(below, normal);

            remaining = above;
        }

        triangles.add(remaining, normal);
    }

    /** Splits a convex face by a plane across an axis. A face that lies on the plane goes below, once. */
    private static void split(List<Corner> face, int axis, float plane, List<Corner> below, List<Corner> above)
    {
        if (face.stream().allMatch((corner) -> corner.get(axis) - plane <= ON_PLANE))
        {
            below.addAll(face);

            return;
        }

        if (face.stream().allMatch((corner) -> corner.get(axis) - plane >= -ON_PLANE))
        {
            above.addAll(face);

            return;
        }

        for (int i = 0; i < face.size(); i++)
        {
            Corner corner = face.get(i);
            Corner next = face.get((i + 1) % face.size());
            float side = corner.get(axis) - plane;
            float nextSide = next.get(axis) - plane;

            if (side <= ON_PLANE)
            {
                below.add(corner);
            }

            if (side >= -ON_PLANE)
            {
                above.add(corner);
            }

            if (side < -ON_PLANE && nextSide > ON_PLANE || side > ON_PLANE && nextSide < -ON_PLANE)
            {
                Corner cut = corner.cut(next, axis, plane);

                below.add(cut);
                above.add(cut);
            }
        }
    }
}

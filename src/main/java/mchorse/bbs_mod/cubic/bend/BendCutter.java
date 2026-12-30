package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Gathers the triangles of a limb in the axes of the limb, cut by the planes across its joint. */
final class BendCutter
{
    private static final float EPSILON = 0.0001F;
    /** A corner this close to a cut is on it, so rounding does not leave slivers. */
    private static final float ON_PLANE = 0.00001F;
    static final float NO_AREA = 1.0E-12F;
    private static final float[] NONE = {};

    final List<Float> positions = new ArrayList<>();
    final List<Float> normals = new ArrayList<>();
    final List<Float> uvs = new ArrayList<>();
    final List<Float> middles = new ArrayList<>();
    /** The box of the UV of the whole face each triangle was cut from: the smallest u and v, then the biggest. */
    final List<Float> bounds = new ArrayList<>();
    final List<Float> windings = new ArrayList<>();
    /** The triangle each one was cut from, in the order they were given. */
    final List<Integer> sources = new ArrayList<>();

    private final Vector3f pivot;
    private final int axis;
    private final Quaternionf toLimb;
    private final float[] zone;
    private float[] planes;
    private int source = -1;
    private final Vector2f minUv = new Vector2f();
    private final Vector2f maxUv = new Vector2f();

    /** A corner of a face: its position in pixels from the pivot, its normal and its UV. */
    private record Corner(Vector3f position, Vector3f normal, Vector2f uv)
    {
        private float get(int axis)
        {
            return this.position.get(axis);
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
                new Vector3f(this.position).lerp(other.position, factor).setComponent(axis, plane),
                new Vector3f(this.normal).lerp(other.normal, factor),
                new Vector2f(this.uv).lerp(other.uv, factor)
            );
        }
    }

    BendCutter(Vector3f pivot, BoneBend bend, float[] zone)
    {
        this.pivot = pivot;
        this.axis = bend.axis;
        this.toLimb = bend.frame.conjugate(new Quaternionf());
        this.zone = zone;
        this.planes = zone;
    }

    int getVertexCount()
    {
        return this.positions.size() / 3;
    }

    /** Triangles in the space of the vertices of the model (blocks): three positions and normals and two UV per vertex. */
    void addTriangles(float[] positions, float[] normals, float[] uvs)
    {
        Matrix4f matrix = this.getMatrix(new Vector3f(), new Vector3f());

        this.planes = this.zone;

        for (int i = 0; i < positions.length / 9; i++)
        {
            List<Corner> corners = new ArrayList<>();
            Vector2f middle = new Vector2f();

            for (int vertex = i * 3; vertex < i * 3 + 3; vertex++)
            {
                int index = vertex * 3;
                Corner corner = new Corner(
                    matrix.transformPosition(new Vector3f(positions[index], positions[index + 1], positions[index + 2]).mul(16F)),
                    matrix.transformDirection(new Vector3f(normals[index], normals[index + 1], normals[index + 2])),
                    new Vector2f(uvs[vertex * 2], uvs[vertex * 2 + 1])
                );

                corners.add(corner);
                middle.add(corner.uv);
            }

            this.source = i;
            this.addFace(corners, middle.mul(1F / 3F), false);
        }
    }

    void addCube(ModelCube cube)
    {
        this.planes = cube.rigid ? NONE : this.zone;

        Matrix4f matrix = this.getMatrix(cube.pivot, cube.rotate);

        for (ModelQuad quad : cube.quads)
        {
            /* The renderers draw nothing else */
            if (quad.vertices.size() != 4)
            {
                continue;
            }

            List<Corner> corners = new ArrayList<>();
            Vector2f middle = new Vector2f();

            for (ModelVertex vertex : quad.vertices)
            {
                Vector3f normal = matrix.transformDirection(new Vector3f(quad.normalOf(vertex)));

                corners.add(new Corner(matrix.transformPosition(new Vector3f(vertex.vertex).mul(16F)), normal, new Vector2f(vertex.uv)));
                middle.add(vertex.uv);
            }

            middle.mul(0.25F);

            /* On a rounded edge the light goes around it, as on a mesh */
            boolean flat = quad.vertices.stream().allMatch((vertex) -> vertex.normal == null || vertex.normal.equals(quad.normal));

            if (isParallelogram(corners))
            {
                this.addFace(corners, middle, flat);
            }
            else
            {
                /* A sculpted face is not flat: cut the two triangles that are drawn, not the quad */
                this.addFace(List.of(corners.get(0), corners.get(1), corners.get(2)), middle, flat);
                this.addFace(List.of(corners.get(0), corners.get(2), corners.get(3)), middle, flat);
            }
        }
    }

    void addMesh(ModelMesh mesh, ShapeKeys keys, int textureWidth, int textureHeight)
    {
        this.planes = this.zone;

        Matrix4f matrix = this.getMatrix(mesh.origin, mesh.rotate);

        for (int i = 0, c = mesh.baseData.vertices.size() / 3; i < c; i++)
        {
            List<Corner> corners = new ArrayList<>();
            Vector2f middle = new Vector2f();

            for (int j = 0; j < 3; j++)
            {
                Corner corner = new Corner(new Vector3f(), new Vector3f(), new Vector2f());

                mesh.readVertex(i * 3 + j, keys, corner.position, corner.normal, corner.uv);
                matrix.transformPosition(corner.position);
                matrix.transformDirection(corner.normal);
                corner.uv.set(corner.uv.x / textureWidth, corner.uv.y / textureHeight);
                middle.add(corner.uv);
                corners.add(corner);
            }

            this.addFace(corners, middle.mul(1F / 3F), false);
        }
    }

    /** From the space of the vertices of a cube or a mesh, in pixels, to the one of the bend; the order of CubicCubeRenderer. */
    private Matrix4f getMatrix(Vector3f origin, Vector3f rotate)
    {
        return new Matrix4f()
            .rotate(this.toLimb)
            .translate(origin.x - this.pivot.x, origin.y - this.pivot.y, origin.z - this.pivot.z)
            .rotateZ(MathUtils.toRad(rotate.z))
            .rotateY(MathUtils.toRad(rotate.y))
            .rotateX(MathUtils.toRad(rotate.x))
            .translate(-origin.x, -origin.y, -origin.z);
    }

    private void add(List<Corner> polygon, Vector2f middle, boolean flat)
    {
        for (int i = 1; i < polygon.size() - 1; i++)
        {
            this.add(polygon.get(0), polygon.get(i), polygon.get(i + 1), middle, flat);
        }
    }

    private void add(Corner a, Corner b, Corner c, Vector2f middle, boolean flat)
    {
        Vector3f cross = new Vector3f(b.position).sub(a.position).cross(new Vector3f(c.position).sub(a.position));

        /* A triangle without area is not visible, and has no normal */
        if (cross.lengthSquared() < NO_AREA)
        {
            return;
        }

        for (Corner corner : List.of(a, b, c))
        {
            for (int i = 0; i < 3; i++)
            {
                this.positions.add(corner.position.get(i));
                this.normals.add(corner.normal.get(i));
            }

            this.uvs.add(corner.uv.x);
            this.uvs.add(corner.uv.y);
            this.middles.add(middle.x);
            this.middles.add(middle.y);
        }

        this.windings.add(!flat ? 0F : cross.dot(a.normal) < 0F ? -1F : 1F);
        this.sources.add(this.source);
        this.bounds.add(this.minUv.x);
        this.bounds.add(this.minUv.y);
        this.bounds.add(this.maxUv.x);
        this.bounds.add(this.maxUv.y);
    }

    private static boolean isParallelogram(List<Corner> corners)
    {
        Corner a = corners.get(0);
        Corner b = corners.get(1);
        Corner c = corners.get(2);
        Corner d = corners.get(3);

        return new Vector3f(a.position).add(c.position).sub(b.position).sub(d.position).lengthSquared() < EPSILON * EPSILON
            && Math.abs(a.uv.x + c.uv.x - b.uv.x - d.uv.x) < EPSILON
            && Math.abs(a.uv.y + c.uv.y - b.uv.y - d.uv.y) < EPSILON;
    }

    private void addFace(List<Corner> face, Vector2f middle, boolean flat)
    {
        List<Corner> remaining = face;

        this.minUv.set(face.get(0).uv);
        this.maxUv.set(face.get(0).uv);

        for (Corner corner : face)
        {
            this.minUv.min(corner.uv);
            this.maxUv.max(corner.uv);
        }

        for (float plane : this.planes)
        {
            List<Corner> below = new ArrayList<>();
            List<Corner> above = new ArrayList<>();

            split(remaining, this.axis, plane, below, above);
            this.add(below, middle, flat);

            remaining = above;
        }

        this.add(remaining, middle, flat);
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

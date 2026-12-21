package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.cubic.data.model.ModelQuad;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The geometry of a bone as triangles, cut across the zone of its joint so it can curve. The cuts are only along the axis of
 * the limb: around it every edge turns as a whole, so more cuts would not change the shape.
 */
public final class BendMesh
{
    /** How many slices the zone that curves is cut into. */
    public static final int SLICES = 12;

    private static final float EPSILON = 0.0001F;
    /** A corner this close to a cut is on it, so rounding does not leave slivers. */
    private static final float ON_PLANE = 0.00001F;
    private static final float NO_AREA = 1.0E-12F;

    private final Vector3f pivot;
    private final int axis;
    private final Quaternionf toLimb;
    /** The triangles at rest, in pixels from the pivot of the limb and in its axes. */
    private final float[] rest;
    private final float[] normals;
    private final float[] uvs;
    private final float[] middles;
    /** For a flat triangle, whether its winding agrees with its normal (1 or -1); 0 for one with a normal per vertex. */
    private final float[] windings;
    /** Every vertex turns as its ring does: the vertices at the same position along the axis. */
    private final int[] rings;
    private final float[] ringPositions;
    /** The first vertex and the number of vertices of every cube that has any, and of the meshes together. */
    private final List<int[]> pieces = new ArrayList<>();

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

    /** The triangles while they are gathered. */
    private static final class Triangles
    {
        private final List<Float> positions = new ArrayList<>();
        private final List<Float> normals = new ArrayList<>();
        private final List<Float> uvs = new ArrayList<>();
        private final List<Float> middles = new ArrayList<>();
        private final List<Float> windings = new ArrayList<>();

        private int getVertexCount()
        {
            return this.positions.size() / 3;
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
        }
    }

    /**
     * @param keys the shape keys the meshes are read with, or {@code null}
     */
    public BendMesh(ModelGroup group, BoneBend bend, ShapeKeys keys)
    {
        Triangles triangles = new Triangles();
        float[] planes = getPlanes(bend);
        List<int[]> rigid = new ArrayList<>();

        this.pivot = new Vector3f(group.getLimb().initial.pivot);
        this.axis = bend.axis;
        this.toLimb = bend.frame.conjugate(new Quaternionf());

        for (ModelCube cube : group.cubes)
        {
            int first = triangles.getVertexCount();

            this.addCube(triangles, cube, cube.rigid ? new float[0] : planes);
            this.addPiece(first, triangles.getVertexCount() - first);

            if (cube.rigid)
            {
                rigid.add(new int[] {first, triangles.getVertexCount()});
            }
        }

        int first = triangles.getVertexCount();

        for (ModelMesh mesh : group.meshes)
        {
            this.addMesh(triangles, mesh, keys, group.owner.textureWidth, group.owner.textureHeight, planes);
        }

        this.addPiece(first, triangles.getVertexCount() - first);

        this.rest = CollectionUtils.toArray(triangles.positions);
        this.normals = CollectionUtils.toArray(triangles.normals);
        this.uvs = CollectionUtils.toArray(triangles.uvs);
        this.middles = CollectionUtils.toArray(triangles.middles);
        this.windings = CollectionUtils.toArray(triangles.windings);
        this.rings = new int[this.getVertexCount()];

        Map<Float, Integer> positions = new HashMap<>();
        List<Float> ordered = new ArrayList<>();

        for (int i = 0; i < this.rings.length; i++)
        {
            /* Out of the zone the whole half turns the same */
            int vertex = i;
            boolean still = rigid.stream().anyMatch((range) -> vertex >= range[0] && vertex < range[1]);
            float position = still
                ? planes[bend.positive ? 0 : SLICES]
                : MathUtils.clamp(this.rest[i * 3 + this.axis], planes[0], planes[SLICES]);

            this.rings[i] = positions.computeIfAbsent(position, (key) ->
            {
                ordered.add(key);

                return ordered.size() - 1;
            });
        }

        this.ringPositions = CollectionUtils.toArray(ordered);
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

    /** Two per vertex, as the faces have them. The bend does not change them. */
    public float[] getUvs()
    {
        return this.uvs;
    }

    /** Two per vertex: the middle of the UV of the whole face each vertex was cut from. */
    public float[] getMiddles()
    {
        return this.middles;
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
        Matrix4f[] turns = new Matrix4f[this.ringPositions.length];
        Vector3f[] corners = {new Vector3f(), new Vector3f(), new Vector3f()};
        Vector3f normal = new Vector3f();

        for (int i = 0; i < turns.length; i++)
        {
            turns[i] = deformer.getMatrix(this.ringPositions[i], new Matrix4f());
        }

        for (int i = 0; i < this.windings.length; i++)
        {
            for (int j = 0; j < 3; j++)
            {
                int vertex = i * 3 + j;
                int index = vertex * 3;

                turns[this.rings[vertex]].transformPosition(corners[j].set(this.rest[index], this.rest[index + 1], this.rest[index + 2]));

                positions[index] = (corners[j].x + this.pivot.x) / 16F;
                positions[index + 1] = (corners[j].y + this.pivot.y) / 16F;
                positions[index + 2] = (corners[j].z + this.pivot.z) / 16F;
            }

            corners[1].sub(corners[0]);
            corners[2].sub(corners[0]);
            corners[1].cross(corners[2], normal).mul(this.windings[i]);

            /* A triangle of a mesh, or one the fold closed */
            boolean turned = normal.lengthSquared() < NO_AREA;

            for (int j = 0; j < 3; j++)
            {
                int vertex = i * 3 + j;
                int index = vertex * 3;

                if (turned)
                {
                    turns[this.rings[vertex]].transformDirection(normal.set(this.normals[index], this.normals[index + 1], this.normals[index + 2]));
                }

                if (normal.lengthSquared() > 0F)
                {
                    normal.normalize();
                }

                normals[index] = normal.x;
                normals[index + 1] = normal.y;
                normals[index + 2] = normal.z;
            }
        }
    }

    private void addPiece(int first, int count)
    {
        if (count > 0)
        {
            this.pieces.add(new int[] {first, count});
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

    private void addCube(Triangles triangles, ModelCube cube, float[] planes)
    {
        Matrix4f matrix = this.getMatrix(cube.pivot, cube.rotate);

        for (ModelQuad quad : cube.quads)
        {
            /* The renderers draw nothing else */
            if (quad.vertices.size() != 4)
            {
                continue;
            }

            Vector3f normal = matrix.transformDirection(new Vector3f(quad.normal));
            List<Corner> corners = new ArrayList<>();
            Vector2f middle = new Vector2f();

            for (ModelVertex vertex : quad.vertices)
            {
                corners.add(new Corner(matrix.transformPosition(new Vector3f(vertex.vertex).mul(16F)), normal, new Vector2f(vertex.uv)));
                middle.add(vertex.uv);
            }

            middle.mul(0.25F);

            if (isParallelogram(corners))
            {
                this.addFace(triangles, corners, middle, true, planes);
            }
            else
            {
                /* A sculpted face is not flat: cut the two triangles that are drawn, not the quad */
                this.addFace(triangles, List.of(corners.get(0), corners.get(1), corners.get(2)), middle, true, planes);
                this.addFace(triangles, List.of(corners.get(0), corners.get(2), corners.get(3)), middle, true, planes);
            }
        }
    }

    private void addMesh(Triangles triangles, ModelMesh mesh, ShapeKeys keys, int textureWidth, int textureHeight, float[] planes)
    {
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

            this.addFace(triangles, corners, middle.mul(1F / 3F), false, planes);
        }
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

    private void addFace(Triangles triangles, List<Corner> face, Vector2f middle, boolean flat, float[] planes)
    {
        List<Corner> remaining = face;

        for (float plane : planes)
        {
            List<Corner> below = new ArrayList<>();
            List<Corner> above = new ArrayList<>();

            split(remaining, this.axis, plane, below, above);
            triangles.add(below, middle, flat);

            remaining = above;
        }

        triangles.add(remaining, middle, flat);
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

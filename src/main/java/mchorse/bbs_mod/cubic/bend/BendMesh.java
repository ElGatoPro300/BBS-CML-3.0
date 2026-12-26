package mchorse.bbs_mod.cubic.bend;

import mchorse.bbs_mod.cubic.data.model.ModelCube;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelMesh;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import mchorse.bbs_mod.utils.CollectionUtils;
import mchorse.bbs_mod.utils.MathUtils;

import org.joml.Matrix4f;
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

    private final Vector3f pivot;
    private final int axis;
    /** The triangles at rest, in pixels from the pivot of the limb and in its axes. */
    private float[] rest;
    private float[] normals;
    private float[] uvs;
    private float[] middles;
    /** How much the UV of each triangle changes for a pixel along the axis, and the box of the UV of its face. */
    private float[] slopes;
    private float[] bounds;
    /** For a flat triangle, whether its winding agrees with its normal (1 or -1); 0 for one with a normal per vertex. */
    private float[] windings;
    /** Every vertex turns as its ring does: the vertices at the same position along the axis. */
    private int[] rings;
    private float[] ringPositions;
    /** The ring of what stays with the half that does not move, or -1. */
    private int stillRing = -1;
    private int[] sources;
    /** The first vertex and the number of vertices of every cube that has any, and of the meshes together. */
    private final List<int[]> pieces = new ArrayList<>();

    /**
     * @param keys the shape keys the meshes are read with, or {@code null}
     */
    public BendMesh(ModelGroup group, BoneBend bend, ShapeKeys keys)
    {
        this.pivot = new Vector3f(group.getLimb().initial.pivot);
        this.axis = bend.axis;

        float[] planes = getPlanes(bend);
        BendCutter cutter = new BendCutter(this.pivot, bend, planes);
        List<int[]> rigid = new ArrayList<>();

        for (ModelCube cube : group.cubes)
        {
            int first = cutter.getVertexCount();

            cutter.addCube(cube);
            this.addPiece(first, cutter.getVertexCount() - first);

            if (cube.rigid)
            {
                rigid.add(new int[] {first, cutter.getVertexCount()});
            }
        }

        int first = cutter.getVertexCount();

        for (ModelMesh mesh : group.meshes)
        {
            cutter.addMesh(mesh, keys, group.owner.textureWidth, group.owner.textureHeight);
        }

        this.addPiece(first, cutter.getVertexCount() - first);
        this.setTriangles(cutter, bend, planes, rigid);
    }

    /**
     * Triangles made from the ones of a limb (its outline), in the space of its vertices, in blocks.
     *
     * @param positions three per vertex
     * @param normals three per vertex
     * @param uvs two per vertex
     */
    public BendMesh(ModelGroup group, BoneBend bend, float[] positions, float[] normals, float[] uvs)
    {
        this.pivot = new Vector3f(group.getLimb().initial.pivot);
        this.axis = bend.axis;

        float[] planes = getPlanes(bend);
        BendCutter cutter = new BendCutter(this.pivot, bend, planes);

        cutter.addTriangles(positions, normals, uvs);
        this.setTriangles(cutter, bend, planes, List.of());
    }

    private void setTriangles(BendCutter cutter, BoneBend bend, float[] planes, List<int[]> rigid)
    {
        this.rest = CollectionUtils.toArray(cutter.positions);
        this.normals = CollectionUtils.toArray(cutter.normals);
        this.uvs = CollectionUtils.toArray(cutter.uvs);
        this.middles = CollectionUtils.toArray(cutter.middles);
        this.windings = CollectionUtils.toArray(cutter.windings);
        this.bounds = CollectionUtils.toArray(cutter.bounds);
        this.slopes = this.createSlopes();
        this.sources = cutter.sources.stream().mapToInt(Integer::intValue).toArray();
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

            if (still)
            {
                if (this.stillRing < 0)
                {
                    this.stillRing = ordered.size();
                    ordered.add(position);
                }

                this.rings[i] = this.stillRing;

                continue;
            }

            this.rings[i] = positions.computeIfAbsent(position, (key) ->
            {
                ordered.add(key);

                return ordered.size() - 1;
            });
        }

        this.ringPositions = CollectionUtils.toArray(ordered);
    }

    private float[] createSlopes()
    {
        float[] slopes = new float[this.windings.length * 2];
        Vector3f first = new Vector3f();
        Vector3f second = new Vector3f();

        for (int i = 0; i < this.windings.length; i++)
        {
            int at = i * 9;
            int uv = i * 6;

            first.set(this.rest[at + 3] - this.rest[at], this.rest[at + 4] - this.rest[at + 1], this.rest[at + 5] - this.rest[at + 2]);
            second.set(this.rest[at + 6] - this.rest[at], this.rest[at + 7] - this.rest[at + 1], this.rest[at + 8] - this.rest[at + 2]);

            /* The axis as a sum of two edges, as near as the plane of the triangle allows */
            float a = first.dot(first);
            float b = first.dot(second);
            float c = second.dot(second);
            float d = first.get(this.axis);
            float e = second.get(this.axis);
            float determinant = a * c - b * b;
            float x = (d * c - e * b) / determinant;
            float y = (e * a - d * b) / determinant;

            for (int j = 0; j < 2; j++)
            {
                slopes[i * 2 + j] = x * (this.uvs[uv + 2 + j] - this.uvs[uv + j]) + y * (this.uvs[uv + 4 + j] - this.uvs[uv + j]);
            }
        }

        return slopes;
    }

    static float[] getPlanes(BoneBend bend)
    {
        float[] planes = new float[SLICES + 1];

        for (int i = 0; i <= SLICES; i++)
        {
            planes[i] = bend.offset + bend.getSpan() * (i / (float) SLICES - 0.5F);
        }

        return planes;
    }

    public int getVertexCount()
    {
        return this.rest.length / 3;
    }

    /** Three per vertex, before the joint turns, in blocks from the pivot of the limb and in its axes. */
    public float[] createRest()
    {
        float[] rest = this.rest.clone();

        for (int i = 0; i < rest.length; i++)
        {
            rest[i] /= 16F;
        }

        return rest;
    }

    /** Two per vertex, as the faces have them at rest. */
    public float[] getUvs()
    {
        return this.uvs;
    }

    /** Two per vertex: the middle of the UV of the whole face each vertex was cut from. */
    public float[] getMiddles()
    {
        return this.middles;
    }

    /** Four per triangle: the box of the UV of the face it was cut from, its least u and v and its most. They slide in it while the limb bends. */
    public float[] getBounds()
    {
        return this.bounds;
    }

    /** The triangle each triangle was cut from, for a mesh that was given as triangles. */
    public int[] getSources()
    {
        return this.sources;
    }

    /** Where the middle of a triangle is along the axis of the limb, at rest. */
    public float getPosition(int triangle)
    {
        int index = triangle * 9 + this.axis;

        return (this.rest[index] + this.rest[index + 3] + this.rest[index + 6]) / 3F;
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
     * @param uvs two per vertex, or {@code null}
     */
    public void deform(BendDeformer deformer, float[] positions, float[] normals, float[] uvs)
    {
        Matrix4f[] turns = new Matrix4f[this.ringPositions.length];
        Vector3f[] corners = {new Vector3f(), new Vector3f(), new Vector3f()};
        Vector3f normal = new Vector3f();

        if (uvs != null)
        {
            System.arraycopy(this.uvs, 0, uvs, 0, uvs.length);
        }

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

                corners[j].set(this.rest[index], this.rest[index + 1], this.rest[index + 2]);

                if (deformer.isSharp() && this.rings[vertex] != this.stillRing)
                {
                    deformer.transformLimb(corners[j]);

                    if (uvs != null && deformer.getCut() != 0F)
                    {
                        this.slide(uvs, i, vertex, deformer.getCut());
                    }
                }
                else
                {
                    turns[this.rings[vertex]].transformPosition(corners[j]);
                }

                positions[index] = (corners[j].x + this.pivot.x) / 16F;
                positions[index + 1] = (corners[j].y + this.pivot.y) / 16F;
                positions[index + 2] = (corners[j].z + this.pivot.z) / 16F;
            }

            corners[1].sub(corners[0]);
            corners[2].sub(corners[0]);
            corners[1].cross(corners[2], normal).mul(this.windings[i]);

            /* On a curve the normals turn with their rings, so the light runs along it: with one per triangle, the two of each slice
             * twist apart and show as stripes. Also for a triangle of a mesh, or one the fold closed */
            boolean turned = !deformer.isSharp() || normal.lengthSquared() < BendCutter.NO_AREA;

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

    private void slide(float[] uvs, int triangle, int vertex, float distance)
    {
        for (int i = 0; i < 2; i++)
        {
            float moved = uvs[vertex * 2 + i] + this.slopes[triangle * 2 + i] * distance;

            uvs[vertex * 2 + i] = MathUtils.clamp(moved, this.bounds[triangle * 4 + i], this.bounds[triangle * 4 + 2 + i]);
        }
    }

    private void addPiece(int first, int count)
    {
        if (count > 0)
        {
            this.pieces.add(new int[] {first, count});
        }
    }
}

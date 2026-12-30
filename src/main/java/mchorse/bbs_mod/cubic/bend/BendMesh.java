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
    /** How many slices the zone of a curve is cut into. */
    private static final int SLICES = 12;
    /** How many slices the twist of a sharp joint is cut into, on each side of the corner. */
    private static final int TWIST_SLICES = 4;

    private final Vector3f pivot;
    private final int axis;
    /** Where the limb is cut along the axis, in order. */
    private final float[] planes;
    /** The triangles at rest, in pixels from the pivot of the limb and in its axes. */
    private float[] rest;
    private float[] normals;
    private float[] uvs;
    private float[] middles;
    /** The box of the UV of the face of each triangle. */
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

        this.planes = getPlanes(bend);

        BendCutter cutter = new BendCutter(this.pivot, bend, this.planes);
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
        this.setTriangles(cutter, bend, rigid);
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

        this.planes = getPlanes(bend);

        BendCutter cutter = new BendCutter(this.pivot, bend, this.planes);

        cutter.addTriangles(positions, normals, uvs);
        this.setTriangles(cutter, bend, List.of());
    }

    private void setTriangles(BendCutter cutter, BoneBend bend, List<int[]> rigid)
    {
        this.rest = CollectionUtils.toArray(cutter.positions);
        this.normals = CollectionUtils.toArray(cutter.normals);
        this.uvs = CollectionUtils.toArray(cutter.uvs);
        this.middles = CollectionUtils.toArray(cutter.middles);
        this.windings = CollectionUtils.toArray(cutter.windings);
        this.bounds = CollectionUtils.toArray(cutter.bounds);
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
                ? this.planes[bend.positive ? 0 : this.planes.length - 1]
                : MathUtils.clamp(this.rest[i * 3 + this.axis], this.planes[0], this.planes[this.planes.length - 1]);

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

    static float[] getPlanes(BoneBend bend)
    {
        float[] planes;

        if (bend.smooth)
        {
            planes = new float[SLICES + 1];

            for (int i = 0; i <= SLICES; i++)
            {
                planes[i] = bend.getSize() * (i / (float) SLICES - 0.5F);
            }
        }
        else
        {
            /* The corner is always as long, and only a twist takes the size */
            float twist = bend.twists() ? Math.max(0F, bend.getSize() / 2F - BendCorner.LENGTH) : 0F;
            int slices = twist > 0F ? TWIST_SLICES : 0;
            int middle = slices + 1;

            planes = new float[middle * 2 + 1];

            for (int i = 0; i <= slices; i++)
            {
                float distance = BendCorner.LENGTH + (slices == 0 ? 0F : twist * i / slices);

                planes[middle - 1 - i] = -distance;
                planes[middle + 1 + i] = distance;
            }
        }

        for (int i = 0; i < planes.length; i++)
        {
            planes[i] += bend.offset;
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

    /** Four per triangle: the box of the UV of the face it was cut from, its least u and v and its most. */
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

    /** The slice a triangle is in, from 0; the parts of the limb before the first cut and after the last one count too. */
    public int getSlice(int triangle)
    {
        float position = this.getPosition(triangle);
        int slice = 0;

        while (slice < this.planes.length && this.planes[slice] <= position)
        {
            slice += 1;
        }

        return slice;
    }

    /** A position along the axis of the limb that is inside a slice of {@link #getSlice}. */
    public float getSlicePosition(int slice)
    {
        if (slice == 0)
        {
            return this.planes[0] - 1F;
        }

        return slice == this.planes.length ? this.planes[slice - 1] + 1F : (this.planes[slice - 1] + this.planes[slice]) / 2F;
    }

    public List<int[]> getPieces()
    {
        return this.pieces;
    }

    /**
     * Writes the bent triangles in the space of the vertices of the model (blocks). Their UV do not change.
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

                corners[j].set(this.rest[index], this.rest[index + 1], this.rest[index + 2]);

                if (deformer.isSharp() && this.rings[vertex] != this.stillRing)
                {
                    deformer.transformLimb(corners[j]);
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

    private void addPiece(int first, int count)
    {
        if (count > 0)
        {
            this.pieces.add(new int[] {first, count});
        }
    }
}

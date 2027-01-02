package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The triangles of a mesh that something drew once (a block, an item, a structure): the position, the normal and the UV of every vertex, three vertices to a triangle. The source of the
 * hull of a recorded form (see {@link OutlineRecordedHull}); the recorder that fills it from the vertex consumer of the game is {@link OutlineTriangleRecorder}. No graphics context is
 * needed.
 */
public final class OutlineRecordedMesh
{
    /** The floats of a corner given to {@link #triangle} and {@link #quad}: the position, the normal, the UV. */
    public static final int CORNER = 8;

    private float[] positions = new float[256 * 3];
    private float[] normals = new float[256 * 3];
    private float[] texCoords = new float[256 * 2];
    private int vertices;
    /** Whether the form lets what is behind it be seen where it is drawn (leaves, glass): its silhouette is the one of its boxes, not of its texels. */
    private boolean seeThrough;
    /** Whether its UV read the atlas of the items, and not the one of the blocks. */
    private boolean ofItems;

    private void reserve(int more)
    {
        int needed = this.vertices + more;

        if (needed * 3 > this.positions.length)
        {
            int size = Math.max(needed, this.positions.length / 3 * 2);

            this.positions = Arrays.copyOf(this.positions, size * 3);
            this.normals = Arrays.copyOf(this.normals, size * 3);
            this.texCoords = Arrays.copyOf(this.texCoords, size * 2);
        }
    }

    private void corner(float[] corners, int index)
    {
        int at = index * CORNER;
        int v = this.vertices++;

        this.positions[v * 3] = corners[at];
        this.positions[v * 3 + 1] = corners[at + 1];
        this.positions[v * 3 + 2] = corners[at + 2];
        this.normals[v * 3] = corners[at + 3];
        this.normals[v * 3 + 1] = corners[at + 4];
        this.normals[v * 3 + 2] = corners[at + 5];
        this.texCoords[v * 2] = corners[at + 6];
        this.texCoords[v * 2 + 1] = corners[at + 7];
    }

    /** Adds a triangle from three corners ({@link #CORNER} floats each, in the winding the game drew them). */
    public void triangle(float[] corners)
    {
        this.reserve(3);
        this.corner(corners, 0);
        this.corner(corners, 1);
        this.corner(corners, 2);
    }

    /** Adds a quad from four corners as the two triangles the game splits it into (the corners 0, 1, 2 and 0, 2, 3). */
    public void quad(float[] corners)
    {
        this.reserve(6);
        this.corner(corners, 0);
        this.corner(corners, 1);
        this.corner(corners, 2);
        this.corner(corners, 0);
        this.corner(corners, 2);
        this.corner(corners, 3);
    }

    /** @param seeThrough whether the form draws cutout or translucent faces */
    public void seeThrough(boolean seeThrough)
    {
        this.seeThrough = seeThrough;
    }

    public boolean isSeeThrough()
    {
        return this.seeThrough;
    }

    /** Says that its UV read the atlas of the items ({@code TextureBinds.ITEMS}). */
    public void readsItems()
    {
        this.ofItems = true;
    }

    public boolean isOfItems()
    {
        return this.ofItems;
    }

    /** The faces of a quad as a sorted key: two quads with the same corners are the same face. */
    private record FaceKey(long a, long b, long c, long d)
    {}

    /**
     * @return the mesh without the faces that two quads share: a face of one block against the face of the block next to it (the same four corners, looking at each other) is not on
     *         the surface of the whole, and the outline of the whole has no lines there. The mesh must be quads (six vertices each); another one is returned as it is.
     */
    public OutlineRecordedMesh withoutSharedFaces()
    {
        if (this.vertices == 0 || this.vertices % 6 != 0)
        {
            return this;
        }

        int quads = this.vertices / 6;
        Map<FaceKey, List<Integer>> faces = new HashMap<>();

        for (int q = 0; q < quads; q++)
        {
            long[] keys = {OutlineWeld.key(this.positions, q * 6), OutlineWeld.key(this.positions, q * 6 + 1), OutlineWeld.key(this.positions, q * 6 + 2), OutlineWeld.key(this.positions, q * 6 + 5)};

            Arrays.sort(keys);
            faces.computeIfAbsent(new FaceKey(keys[0], keys[1], keys[2], keys[3]), (key) -> new ArrayList<>(2)).add(q);
        }

        boolean[] dropped = new boolean[quads];
        int kept = quads;

        for (List<Integer> same : faces.values())
        {
            for (int i = 0; i < same.size(); i++)
            {
                for (int j = i + 1; j < same.size() && !dropped[same.get(i)]; j++)
                {
                    if (!dropped[same.get(j)] && this.facing(same.get(i), same.get(j)) < -0.5F)
                    {
                        dropped[same.get(i)] = true;
                        dropped[same.get(j)] = true;
                        kept -= 2;
                    }
                }
            }
        }

        if (kept == quads)
        {
            return this;
        }

        OutlineRecordedMesh mesh = new OutlineRecordedMesh();

        mesh.seeThrough = this.seeThrough;
        mesh.ofItems = this.ofItems;
        mesh.reserve(kept * 6);

        for (int q = 0; q < quads; q++)
        {
            if (!dropped[q])
            {
                System.arraycopy(this.positions, q * 18, mesh.positions, mesh.vertices * 3, 18);
                System.arraycopy(this.normals, q * 18, mesh.normals, mesh.vertices * 3, 18);
                System.arraycopy(this.texCoords, q * 12, mesh.texCoords, mesh.vertices * 2, 12);
                mesh.vertices += 6;
            }
        }

        return mesh;
    }

    /** @return the dot product of the normals of the first vertices of two quads: -1 for faces that look at each other */
    private float facing(int first, int second)
    {
        int a = first * 6 * 3;
        int b = second * 6 * 3;

        return this.normals[a] * this.normals[b] + this.normals[a + 1] * this.normals[b + 1] + this.normals[a + 2] * this.normals[b + 2];
    }

    /** @return the number of vertices, a multiple of three */
    public int vertexCount()
    {
        return this.vertices;
    }

    public boolean isEmpty()
    {
        return this.vertices == 0;
    }

    /** @return the positions of the vertices, three floats each, as an array of exactly that size */
    public float[] positions()
    {
        return Arrays.copyOf(this.positions, this.vertices * 3);
    }

    public float[] normals()
    {
        return Arrays.copyOf(this.normals, this.vertices * 3);
    }

    public float[] texCoords()
    {
        return Arrays.copyOf(this.texCoords, this.vertices * 2);
    }
}

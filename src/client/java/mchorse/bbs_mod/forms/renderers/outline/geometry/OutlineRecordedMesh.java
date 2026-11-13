package mchorse.bbs_mod.forms.renderers.outline.geometry;

import java.util.Arrays;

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

package mchorse.bbs_mod.forms.renderers.outline.geometry;

/**
 * The part of {@link OutlineTriangleRecorder} that does not need the game: it keeps the position, the normal and the UV of every vertex it is given, in a {@link OutlineRecordedMesh}. Drawing a block, an item
 * or a block entity into it once gives the triangles of the hull. The layers of those draws are made of quads, so the vertices come four to a quad and a quad is kept as two triangles; the
 * vertices of a quad are written as soon as the next one starts or {@link #finish()} is called, since a vertex has no end of its own. The color, the overlay and the light are not kept.
 */
public final class OutlineCornerRecorder
{
    private final OutlineRecordedMesh mesh;
    private final boolean quads;
    private final int size;
    private final float[] corners;
    private int filled;

    /** @param quads whether the vertices come four to a quad (the layers of blocks and items) or three to a triangle */
    public OutlineCornerRecorder(OutlineRecordedMesh mesh, boolean quads)
    {
        this.mesh = mesh;
        this.quads = quads;
        this.size = quads ? 4 : 3;
        this.corners = new float[this.size * OutlineRecordedMesh.CORNER];
    }

    public void vertex(float x, float y, float z)
    {
        if (this.filled == this.size)
        {
            this.flush();
        }

        int at = this.filled * OutlineRecordedMesh.CORNER;

        this.filled += 1;
        this.corners[at] = x;
        this.corners[at + 1] = y;
        this.corners[at + 2] = z;
        this.corners[at + 3] = 0F;
        this.corners[at + 4] = 0F;
        this.corners[at + 5] = 0F;
        this.corners[at + 6] = 0F;
        this.corners[at + 7] = 0F;
    }

    public void texture(float u, float v)
    {
        int at = (this.filled - 1) * OutlineRecordedMesh.CORNER;

        this.corners[at + 6] = u;
        this.corners[at + 7] = v;
    }

    public void normal(float x, float y, float z)
    {
        int at = (this.filled - 1) * OutlineRecordedMesh.CORNER;

        this.corners[at + 3] = x;
        this.corners[at + 4] = y;
        this.corners[at + 5] = z;
    }

    private void flush()
    {
        if (this.quads)
        {
            this.mesh.quad(this.corners);
        }
        else
        {
            this.mesh.triangle(this.corners);
        }

        this.filled = 0;
    }

    /** Keeps the last quad (or triangle), which is still waiting for the vertex that would end it. Call it when the draw is done. */
    public void finish()
    {
        if (this.filled == this.size)
        {
            this.flush();
        }

        this.filled = 0;
    }
}

package mchorse.bbs_mod.forms.renderers.outline.geometry;

import mchorse.bbs_mod.platform.VertexSink;

/**
 * A vertex consumer that writes nothing to the screen: it keeps the position, the normal and the UV of every vertex it is given, in a {@link OutlineRecordedMesh}. Drawing a block, an item
 * or a block entity into it once gives the triangles of the hull. The color, the overlay and the light are not kept. The work is done by {@link OutlineCornerRecorder}; call
 * {@link #finish()} when the draw is done.
 */
public final class OutlineTriangleRecorder extends VertexSink
{
    private final OutlineCornerRecorder corners;

    /** @param quads whether the vertices come four to a quad (the layers of blocks and items) or three to a triangle */
    public OutlineTriangleRecorder(OutlineRecordedMesh mesh, boolean quads)
    {
        this.corners = new OutlineCornerRecorder(mesh, quads);
    }

    @Override
    protected void onPosition(float x, float y, float z)
    {
        this.corners.vertex(x, y, z);
    }

    @Override
    protected void onColor(int red, int green, int blue, int alpha)
    {}

    @Override
    protected void onTexture(float u, float v)
    {
        this.corners.texture(u, v);
    }

    @Override
    protected void onOverlay(int u, int v)
    {}

    @Override
    protected void onLight(int u, int v)
    {}

    @Override
    protected void onNormal(float x, float y, float z)
    {
        this.corners.normal(x, y, z);
    }

    /** Keeps the last quad (or triangle), which is still waiting for the vertex that would end it. */
    public void finish()
    {
        this.corners.finish();
    }
}

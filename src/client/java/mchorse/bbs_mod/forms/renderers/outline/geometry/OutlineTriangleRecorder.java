package mchorse.bbs_mod.forms.renderers.outline.geometry;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * A vertex consumer that writes nothing to the screen: it keeps the position, the normal and the UV of every vertex it is given, in a {@link OutlineRecordedMesh}. Drawing a block, an item
 * or a block entity into it once gives the triangles of the hull. The color, the overlay and the light are not kept. The work is done by {@link OutlineCornerRecorder}; call
 * {@link #finish()} when the draw is done.
 */
public final class OutlineTriangleRecorder implements VertexConsumer
{
    private final OutlineCornerRecorder corners;

    /** @param quads whether the vertices come four to a quad (the layers of blocks and items) or three to a triangle */
    public OutlineTriangleRecorder(OutlineRecordedMesh mesh, boolean quads)
    {
        this.corners = new OutlineCornerRecorder(mesh, quads);
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.corners.vertex((float) x, (float) y, (float) z);

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        this.corners.texture(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.corners.normal(x, y, z);

        return this;
    }

    @Override
    public void endVertex()
    {}

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {}

    @Override
    public void unsetDefaultColor()
    {}

    /** Keeps the last quad (or triangle), which is still waiting for the vertex that would end it. */
    public void finish()
    {
        this.corners.finish();
    }
}

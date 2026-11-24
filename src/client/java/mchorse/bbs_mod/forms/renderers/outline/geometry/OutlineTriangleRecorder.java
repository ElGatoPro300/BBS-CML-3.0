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
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.corners.vertex(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.corners.texture(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.corners.normal(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    /** Keeps the last quad (or triangle), which is still waiting for the vertex that would end it. */
    public void finish()
    {
        this.corners.finish();
    }
}

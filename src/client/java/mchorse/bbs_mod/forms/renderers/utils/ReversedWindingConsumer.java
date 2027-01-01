package mchorse.bbs_mod.forms.renderers.utils;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Passes quads on with the vertex order reversed and the normals flipped, so
 * the faces that look away from the viewer become the ones a culled layer
 * keeps. Used for the inner shell of a trim on a soft armor.
 *
 * <p>Vertices arrive as the chain vertex, color, texture, overlay, light,
 * normal, next (the vanilla {@code ModelPart} order); a quad is held until its
 * fourth completed vertex and then written backwards.</p>
 */
public class ReversedWindingConsumer implements VertexConsumer
{
    private final VertexConsumer consumer;
    private final Vertex[] quad = new Vertex[4];
    private int count;

    public ReversedWindingConsumer(VertexConsumer consumer)
    {
        this.consumer = consumer;

        for (int i = 0; i < this.quad.length; i++)
        {
            this.quad[i] = new Vertex();
        }
    }

    private Vertex current()
    {
        return this.quad[this.count];
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        Vertex vertex = this.current();

        vertex.x = (float) x;
        vertex.y = (float) y;
        vertex.z = (float) z;

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        Vertex vertex = this.current();

        vertex.red = red;
        vertex.green = green;
        vertex.blue = blue;
        vertex.alpha = alpha;

        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        Vertex vertex = this.current();

        vertex.u = u;
        vertex.v = v;

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.overlayU = u;
        vertex.overlayV = v;

        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.lightU = u;
        vertex.lightV = v;

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        Vertex vertex = this.current();

        vertex.nx = x;
        vertex.ny = y;
        vertex.nz = z;
        return this;
    }

    @Override
    public void endVertex()
    {
        this.count += 1;

        if (this.count == this.quad.length)
        {
            this.flush();
        }
    }

    @Override
    public void defaultColor(int red, int green, int blue, int alpha)
    {
        for (Vertex vertex : this.quad)
        {
            vertex.red = red;
            vertex.green = green;
            vertex.blue = blue;
            vertex.alpha = alpha;
        }
    }

    @Override
    public void unsetDefaultColor()
    {}

    private void flush()
    {
        for (int i = this.quad.length - 1; i >= 0; i--)
        {
            Vertex v = this.quad[i];

            /* One statement per call, never a chain: the consumers this wraps (the color consumer, the sprite consumer of the
             * trim atlas) return their delegate from vertex(), so a chain would skip them (no alpha, no atlas mapping). */
            this.consumer.vertex(v.x, v.y, v.z);
            this.consumer.color(v.red, v.green, v.blue, v.alpha);
            this.consumer.uv(v.u, v.v);
            this.consumer.overlayCoords(v.overlayU, v.overlayV);
            this.consumer.uv2(v.lightU, v.lightV);
            this.consumer.normal(-v.nx, -v.ny, -v.nz);
            this.consumer.endVertex();
        }

        this.count = 0;
    }

    private static final class Vertex
    {
        private float x;
        private float y;
        private float z;
        private int red;
        private int green;
        private int blue;
        private int alpha;
        private float u;
        private float v;
        private int overlayU;
        private int overlayV;
        private int lightU;
        private int lightV;
        private float nx;
        private float ny;
        private float nz;
    }
}

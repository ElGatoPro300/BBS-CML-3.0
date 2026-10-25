package mchorse.bbs_mod.forms.renderers.utils;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Passes quads on with the vertex order reversed and the normals flipped, so
 * the faces that look away from the viewer become the ones a culled layer
 * keeps. Used for the inner shell of a trim on a soft armor.
 *
 * <p>Vertices arrive as the chain vertex, color, texture, overlay, light,
 * normal (the vanilla {@code ModelPart} order); a quad is held until its
 * fourth normal and then written backwards.</p>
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
    public VertexConsumer setLineWidth(float width)
    {
        this.consumer.setLineWidth(width);

        return this;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        Vertex vertex = this.current();

        vertex.x = x;
        vertex.y = y;
        vertex.z = z;

        return this;
    }

    @Override
    public VertexConsumer setColor(int color)
    {
        return this.setColor((color >> 16) & 255, (color >> 8) & 255, color & 255, (color >>> 24) & 255);
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        Vertex vertex = this.current();

        vertex.red = red;
        vertex.green = green;
        vertex.blue = blue;
        vertex.alpha = alpha;

        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        Vertex vertex = this.current();

        vertex.u = u;
        vertex.v = v;

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.overlayU = u;
        vertex.overlayV = v;

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.lightU = u;
        vertex.lightV = v;

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        Vertex vertex = this.current();
        vertex.glintU = u;
        vertex.glintV = v;

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        Vertex vertex = this.current();

        vertex.nx = x;
        vertex.ny = y;
        vertex.nz = z;
        this.count += 1;

        if (this.count == this.quad.length)
        {
            this.flush();
        }

        return this;
    }

    private void flush()
    {
        for (int i = this.quad.length - 1; i >= 0; i--)
        {
            Vertex v = this.quad[i];

            /* One statement per call, never a chain: the consumers this wraps (the color consumer, the sprite consumer of the
             * trim atlas) return their delegate from vertex(), so a chain would skip them (no alpha, no atlas mapping). */
            this.consumer.addVertex(v.x, v.y, v.z);
            this.consumer.setColor(v.red, v.green, v.blue, v.alpha);
            this.consumer.setUv(v.u, v.v);
            this.consumer.setUv1(v.overlayU, v.overlayV);
            this.consumer.setUv2(v.lightU, v.lightV);
            this.consumer.setUv3(v.glintU, v.glintV);
            this.consumer.setNormal(-v.nx, -v.ny, -v.nz);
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
        private float glintU;
        private float glintV;
        private float nx;
        private float ny;
        private float nz;
    }
}

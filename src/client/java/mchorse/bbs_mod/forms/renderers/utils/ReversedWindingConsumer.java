package mchorse.bbs_mod.forms.renderers.utils;

import mchorse.bbs_mod.platform.VertexSink;
import mchorse.bbs_mod.platform.Vertices;

import com.mojang.blaze3d.vertex.VertexConsumer;

/**
 * Passes quads on with the vertex order reversed and the normals flipped, so
 * the faces that look away from the viewer become the ones a culled layer
 * keeps. Used for the inner shell of a trim on a soft armor.
 *
 * <p>Vertices arrive as the chain vertex, color, texture, overlay, light,
 * normal (the vanilla {@code ModelPart} order); a quad is held until its
 * fourth completed vertex and then written backwards.</p>
 */
public class ReversedWindingConsumer extends VertexSink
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
    protected void onPosition(float x, float y, float z)
    {
        Vertex vertex = this.current();

        vertex.x = x;
        vertex.y = y;
        vertex.z = z;
    }

    @Override
    protected void onColor(int red, int green, int blue, int alpha)
    {
        Vertex vertex = this.current();

        vertex.red = red;
        vertex.green = green;
        vertex.blue = blue;
        vertex.alpha = alpha;
    }

    @Override
    protected void onTexture(float u, float v)
    {
        Vertex vertex = this.current();

        vertex.u = u;
        vertex.v = v;
    }

    @Override
    protected void onGlintTexture(float u, float v)
    {
        Vertex vertex = this.current();

        vertex.glintU = u;
        vertex.glintV = v;
    }

    @Override
    protected void onOverlay(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.overlayU = u;
        vertex.overlayV = v;
    }

    @Override
    protected void onLight(int u, int v)
    {
        Vertex vertex = this.current();

        vertex.lightU = u;
        vertex.lightV = v;
    }

    @Override
    protected void onNormal(float x, float y, float z)
    {
        Vertex vertex = this.current();

        vertex.nx = x;
        vertex.ny = y;
        vertex.nz = z;
    }

    @Override
    protected void onEnd()
    {
        this.count += 1;

        if (this.count == this.quad.length)
        {
            this.flush();
        }
    }

    @Override
    protected void onFixedColor(int red, int green, int blue, int alpha)
    {
        for (Vertex vertex : this.quad)
        {
            vertex.red = red;
            vertex.green = green;
            vertex.blue = blue;
            vertex.alpha = alpha;
        }
    }

    private void flush()
    {
        for (int i = this.quad.length - 1; i >= 0; i--)
        {
            Vertex v = this.quad[i];

            /* One statement per call, never a chain: the consumers this wraps (the color consumer, the sprite consumer of the
             * trim atlas) return their delegate from vertex(), so a chain would skip them (no alpha, no atlas mapping). */
            Vertices.position(this.consumer, v.x, v.y, v.z);
            Vertices.color(this.consumer, v.red, v.green, v.blue, v.alpha);
            Vertices.texture(this.consumer, v.u, v.v);
            Vertices.glintTexture(this.consumer, v.glintU, v.glintV);
            Vertices.overlay(this.consumer, v.overlayU, v.overlayV);
            Vertices.light(this.consumer, v.lightU, v.lightV);
            Vertices.normal(this.consumer, -v.nx, -v.ny, -v.nz);
            Vertices.end(this.consumer);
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
        private float glintU;
        private float glintV;
        private int overlayU;
        private int overlayV;
        private int lightU;
        private int lightV;
        private float nx;
        private float ny;
        private float nz;
    }
}

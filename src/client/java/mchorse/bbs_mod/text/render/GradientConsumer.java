package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.text.style.TextGlyph;
import mchorse.bbs_mod.text.style.TextGradient;

import org.joml.Matrix4fc;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Gives each corner of a letter the color its place in the text has. */
final class GradientConsumer implements VertexConsumer
{
    private final VertexConsumer target;
    private final TextGradient gradient;
    private final TextGlyph glyph;
    private final int from;
    private final int to;
    private float amount;

    GradientConsumer(VertexConsumer target, TextGradient gradient, TextGlyph glyph, int from, int to)
    {
        this.target = target;
        this.gradient = gradient;
        this.glyph = glyph;
        this.from = from;
        this.to = to;
    }

    @Override
    public VertexConsumer addVertex(Matrix4fc matrix, float x, float y, float z)
    {
        this.amount = this.gradient.at(this.glyph.x() + x * this.glyph.scale(), this.glyph.y() + y * this.glyph.scale());
        this.target.addVertex(matrix, x, y, z);

        return this;
    }

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        this.target.addVertex(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setColor(int red, int green, int blue, int alpha)
    {
        this.target.setColor(this.mix(16), this.mix(8), this.mix(0), this.mix(24));

        return this;
    }

    @Override
    public VertexConsumer setColor(int argb)
    {
        return this.setColor(0, 0, 0, 0);
    }

    private int mix(int shift)
    {
        int a = this.from >> shift & 0xFF;
        int b = this.to >> shift & 0xFF;

        return Math.round(a + (b - a) * this.amount);
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
        this.target.setUv(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v)
    {
        this.target.setUv1(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v)
    {
        this.target.setUv2(u, v);

        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v)
    {
        this.target.setUv3(u, v);

        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z)
    {
        this.target.setNormal(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        this.target.setLineWidth(width);

        return this;
    }
}

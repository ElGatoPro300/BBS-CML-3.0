package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.text.style.TextGlyph;
import mchorse.bbs_mod.text.style.TextGradient;

import net.minecraft.client.render.VertexConsumer;

import org.joml.Matrix4f;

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
    public VertexConsumer vertex(Matrix4f matrix, float x, float y, float z)
    {
        this.amount = this.gradient.at(this.glyph.x() + x * this.glyph.scale(), this.glyph.y() + y * this.glyph.scale());
        this.target.vertex(matrix, x, y, z);

        return this;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.target.vertex(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer color(int red, int green, int blue, int alpha)
    {
        this.target.color(this.mix(16), this.mix(8), this.mix(0), this.mix(24));

        return this;
    }

    private int mix(int shift)
    {
        int a = this.from >> shift & 0xFF;
        int b = this.to >> shift & 0xFF;

        return Math.round(a + (b - a) * this.amount);
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        this.target.texture(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        this.target.overlay(u, v);

        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        this.target.light(u, v);

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.target.normal(x, y, z);

        return this;
    }

    @Override
    public void next()
    {
        this.target.next();
    }

    @Override
    public void fixedColor(int red, int green, int blue, int alpha)
    {
        this.target.fixedColor(red, green, blue, alpha);
    }

    @Override
    public void unfixColor()
    {
        this.target.unfixColor();
    }
}

package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.platform.VertexSink;
import mchorse.bbs_mod.platform.Vertices;
import mchorse.bbs_mod.text.style.TextGlyph;
import mchorse.bbs_mod.text.style.TextGradient;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Gives each corner of a letter the color its place in the text has. */
final class GradientConsumer extends VertexSink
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
    protected VertexConsumer forwardsTo()
    {
        return this.target;
    }

    @Override
    protected void onPosition(Matrix4f matrix, float x, float y, float z)
    {
        this.amount = this.gradient.at(this.glyph.x() + x * this.glyph.scale(), this.glyph.y() + y * this.glyph.scale());
        Vertices.position(this.target, matrix, x, y, z);
    }

    @Override
    protected void onPosition(float x, float y, float z)
    {
        Vertices.position(this.target, x, y, z);
    }

    @Override
    protected void onColor(int red, int green, int blue, int alpha)
    {
        Vertices.color(this.target, this.mix(16), this.mix(8), this.mix(0), this.mix(24));
    }

    private int mix(int shift)
    {
        int a = this.from >> shift & 0xFF;
        int b = this.to >> shift & 0xFF;

        return Math.round(a + (b - a) * this.amount);
    }

    @Override
    protected void onTexture(float u, float v)
    {
        Vertices.texture(this.target, u, v);
    }

    @Override
    protected void onGlintTexture(float u, float v)
    {
        Vertices.glintTexture(this.target, u, v);
    }

    @Override
    protected void onOverlay(int u, int v)
    {
        Vertices.overlay(this.target, u, v);
    }

    @Override
    protected void onLight(int u, int v)
    {
        Vertices.light(this.target, u, v);
    }

    @Override
    protected void onNormal(float x, float y, float z)
    {
        Vertices.normal(this.target, x, y, z);
    }
}

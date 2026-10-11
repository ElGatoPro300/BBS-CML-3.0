package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.VertexConsumer;

/** Keeps Sodium 0.5 on vanilla's per-bone path during selection rendering only. */
public final class MobPickingVertexConsumer implements VertexConsumer
{
    private final VertexConsumer delegate;

    public MobPickingVertexConsumer(VertexConsumer delegate)
    {
        this.delegate = delegate;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z)
    {
        this.delegate.vertex(x, y, z);

        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a)
    {
        this.delegate.color(r, g, b, a);

        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        this.delegate.texture(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        this.delegate.overlay(u, v);

        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        this.delegate.light(u, v);

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.delegate.normal(x, y, z);

        return this;
    }

    @Override
    public void next()
    {
        this.delegate.next();
    }

    @Override
    public void fixedColor(int r, int g, int b, int a)
    {
        this.delegate.fixedColor(r, g, b, a);
    }

    @Override
    public void unfixColor()
    {
        this.delegate.unfixColor();
    }
}

package mchorse.bbs_mod.forms.renderers.mob;

import com.mojang.blaze3d.vertex.VertexConsumer;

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
    public VertexConsumer uv(float u, float v)
    {
        this.delegate.uv(u, v);

        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        this.delegate.overlayCoords(u, v);

        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        this.delegate.uv2(u, v);

        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        this.delegate.normal(x, y, z);

        return this;
    }

    @Override
    public void endVertex()
    {
        this.delegate.endVertex();
    }

    @Override
    public void defaultColor(int r, int g, int b, int a)
    {
        this.delegate.defaultColor(r, g, b, a);
    }

    @Override
    public void unsetDefaultColor()
    {
        this.delegate.unsetDefaultColor();
    }
}

package mchorse.bbs_mod.forms.renderers.mob;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Evaluates vanilla hierarchy transforms for gizmos without submitting geometry. */
public final class DiscardingVertexConsumer implements VertexConsumer
{
    public static final DiscardingVertexConsumer INSTANCE = new DiscardingVertexConsumer();

    private DiscardingVertexConsumer()
    {}

    @Override
    public VertexConsumer addVertex(float x, float y, float z)
    {
        return this;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a)
    {
        return this;
    }

    @Override
    public VertexConsumer setColor(int color)
    {
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width)
    {
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v)
    {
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
        return this;
    }
}

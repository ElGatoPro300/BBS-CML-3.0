package mchorse.bbs_mod.forms.renderers.mob;

import com.mojang.blaze3d.vertex.VertexConsumer;

/** Evaluates vanilla hierarchy transforms for gizmos without submitting geometry. */
public final class DiscardingVertexConsumer implements VertexConsumer
{
    /** @return another one each time: the game joins the buffers of two layers of something enchanted, and it does not take the same one twice */
    public static DiscardingVertexConsumer create()
    {
        return new DiscardingVertexConsumer();
    }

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

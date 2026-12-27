package mchorse.bbs_mod.forms.renderers.mob;

import net.minecraft.client.render.VertexConsumer;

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
    public VertexConsumer vertex(float x, float y, float z)
    {
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a)
    {
        return this;
    }

    @Override
    public VertexConsumer color(int color)
    {
        return this;
    }

    @Override
    public VertexConsumer lineWidth(float width)
    {
        return this;
    }

    @Override
    public VertexConsumer texture(float u, float v)
    {
        return this;
    }

    @Override
    public VertexConsumer overlay(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer light(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        return this;
    }
}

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
    public VertexConsumer vertex(double x, double y, double z)
    {
        return this;
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a)
    {
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v)
    {
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v)
    {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z)
    {
        return this;
    }
    @Override
    public void endVertex()
    {}

    @Override
    public void defaultColor(int r, int g, int b, int a)
    {}

    @Override
    public void unsetDefaultColor()
    {}
}

package mchorse.bbs_mod.forms.renderers.mob;

import mchorse.bbs_mod.platform.VertexSink;

/** Evaluates vanilla hierarchy transforms for gizmos without submitting geometry. */
public final class DiscardingVertexConsumer extends VertexSink
{
    /** @return another one each time: the game joins the buffers of two layers of something enchanted, and it does not take the same one twice */
    public static DiscardingVertexConsumer create()
    {
        return new DiscardingVertexConsumer();
    }

    private DiscardingVertexConsumer()
    {}

    @Override
    protected void onPosition(float x, float y, float z)
    {}

    @Override
    protected void onColor(int r, int g, int b, int a)
    {}

    @Override
    protected void onTexture(float u, float v)
    {}

    @Override
    protected void onOverlay(int u, int v)
    {}

    @Override
    protected void onLight(int u, int v)
    {}

    @Override
    protected void onNormal(float x, float y, float z)
    {}
}

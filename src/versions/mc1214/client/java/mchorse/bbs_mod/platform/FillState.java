package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.RenderPassState;

/** The state of the game around the fill of the picture of a framebuffer form. */
public final class FillState
{
    private FillState()
    {}

    /** @return what puts the state back, with the buffers of the shader pack */
    public static RenderPassState open()
    {
        return new RenderPassState(BBSRendering.isIrisShadersEnabled());
    }
}

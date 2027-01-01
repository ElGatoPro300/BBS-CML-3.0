package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.graphics.RenderPassState;

/** The state of the game around the fill of the picture of a framebuffer form. */
public final class FillState
{
    private FillState()
    {}

    /** @return what puts the state back, or {@code null} when the form already does it */
    public static RenderPassState open()
    {
        return null;
    }
}

package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.DrawState;
import mchorse.bbs_mod.graphics.GlState;

/**
 * The blending and depth state a colour pass sets for a redraw (a glow adds light, a darkening multiplies it). The text
 * layers of vanilla set their own state when they start drawing, after the pass set its own, so the state is read
 * before the text is queued and put back by the hook of the layer.
 */
public final class TextPassState
{
    private TextPassState()
    {}

    /** @return what puts back the state of the pass that is running now */
    public static Runnable capture()
    {
        boolean blend = DrawState.isBlend();
        DrawState.Blend function = DrawState.blend();
        boolean depthMask = DrawState.isDepthWrite();
        int depthFunc = DrawState.depthFunc();

        return () ->
        {
            if (blend)
            {
                GlState.enableBlend();
            }
            else
            {
                GlState.disableBlend();
            }

            function.restore();
            GlState.depthMask(depthMask);
            GlState.depthFunc(depthFunc);
        };
    }
}

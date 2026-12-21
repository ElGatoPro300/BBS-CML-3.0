package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.GlOverrides;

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
        /* The blend and the depth function of the pass are overrides of GlState */
        GlOverrides overrides = GlOverrides.capture();

        return overrides::restore;
    }
}

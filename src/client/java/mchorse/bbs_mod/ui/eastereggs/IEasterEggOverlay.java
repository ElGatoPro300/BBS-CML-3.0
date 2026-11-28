package mchorse.bbs_mod.ui.eastereggs;

import mchorse.bbs_mod.ui.framework.UIRenderingContext;

/**
 * Common client contract for visual/audio easter egg celebration overlays.
 */
public interface IEasterEggOverlay
{
    void trigger();

    void stop();

    void render(UIRenderingContext context, int width, int height);
}

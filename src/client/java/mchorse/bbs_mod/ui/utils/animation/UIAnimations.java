package mchorse.bbs_mod.ui.utils.animation;

import mchorse.bbs_mod.BBSSettings;

/** Client policy shared by decorative transitions, independent of document playback. */
public final class UIAnimations
{
    public static final float DURATION = 150F;

    private UIAnimations()
    {}

    public static boolean isEnabled()
    {
        return BBSSettings.uiAnimations == null || BBSSettings.uiAnimations.get();
    }
}

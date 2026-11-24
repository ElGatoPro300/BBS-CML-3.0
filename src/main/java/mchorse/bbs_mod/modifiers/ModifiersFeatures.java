package mchorse.bbs_mod.modifiers;

import mchorse.bbs_mod.BBSSettings;

/**
 * Runtime feature gate for unfinished modifiers UI. Default is off
 * ({@link ModifiersConstants#FEATURE_ENABLED_DEFAULT}); form/film panels
 * must call this before mounting modifier chrome.
 */
public final class ModifiersFeatures
{
    public static boolean isEnabled()
    {
        return BBSSettings.modifiersEnabled != null && BBSSettings.modifiersEnabled.get();
    }

    private ModifiersFeatures()
    {}
}

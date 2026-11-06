package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.rendering.shadow.PackShadowPatches;

/** Applies the shadow dither patches to shader pack sources while the setting is on. */
public final class ShadowDitherProcessor
{
    private ShadowDitherProcessor()
    {}

    public static boolean isEnabled()
    {
        return BBSSettings.shaderShadowDither != null && BBSSettings.shaderShadowDither.get();
    }

    public static String process(String source)
    {
        if (!isEnabled())
        {
            return source;
        }

        return PackShadowPatches.process(source);
    }
}

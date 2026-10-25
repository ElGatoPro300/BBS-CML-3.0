package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.rendering.shadow.PackShadowPatches;

/** Applies the shadow dither patches to shader pack sources while the setting is on. */
public final class ShadowDitherProcessor
{
    private ShadowDitherProcessor()
    {}

    public static String process(String source)
    {
        if (BBSSettings.shaderShadowDither == null || !BBSSettings.shaderShadowDither.get())
        {
            return source;
        }

        return PackShadowPatches.process(source);
    }
}

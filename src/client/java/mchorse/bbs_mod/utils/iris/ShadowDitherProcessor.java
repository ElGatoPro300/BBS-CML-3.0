package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.rendering.shadow.PackShadowPatches;

/** Applies the shadow dither patches to shader pack sources while the setting is on. */
public final class ShadowDitherProcessor
{
    /** Whether a program of the pack in use took a patch. */
    private static volatile boolean patched;

    private ShadowDitherProcessor()
    {}

    public static boolean isEnabled()
    {
        return BBSSettings.shaderShadowDither != null && BBSSettings.shaderShadowDither.get();
    }

    /** Every program of a pack that BBS adapts has the block of the uniform, so having it does not tell that the shadow one is patched. */
    public static boolean hasPatched()
    {
        return patched;
    }

    /** Another pack is about to load. */
    public static void reset()
    {
        patched = false;
    }

    public static String process(String source)
    {
        if (!isEnabled())
        {
            return source;
        }

        String result = PackShadowPatches.process(source);

        if (result != null && !result.equals(source))
        {
            patched = true;
        }

        return result;
    }
}

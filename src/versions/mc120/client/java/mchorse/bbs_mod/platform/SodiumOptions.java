package mchorse.bbs_mod.platform;

import me.jellysquid.mods.sodium.client.SodiumClientMod;
import me.jellysquid.mods.sodium.client.gui.SodiumGameOptions;

/** The options of Sodium, whose classes changed of package with 1.21. */
public final class SodiumOptions
{
    private SodiumOptions()
    {}

    /** @return how it was */
    public static boolean setBlockFaceCulling(boolean enabled)
    {
        SodiumGameOptions.PerformanceSettings options = SodiumClientMod.options().performance;
        boolean previous = options.useBlockFaceCulling;

        options.useBlockFaceCulling = enabled;

        return previous;
    }
}

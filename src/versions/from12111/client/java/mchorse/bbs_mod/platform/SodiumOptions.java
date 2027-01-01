package mchorse.bbs_mod.platform;

import net.caffeinemc.mods.sodium.client.SodiumClientMod;

/** The options of Sodium, whose classes changed of package with 1.21. */
public final class SodiumOptions
{
    private SodiumOptions()
    {}

    /** @return how it was */
    public static boolean setBlockFaceCulling(boolean enabled)
    {
        net.caffeinemc.mods.sodium.client.gui.SodiumOptions.PerformanceSettings options = SodiumClientMod.options().performance;
        boolean previous = options.useBlockFaceCulling;

        options.useBlockFaceCulling = enabled;

        return previous;
    }
}

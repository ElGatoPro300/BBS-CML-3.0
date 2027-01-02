package mchorse.bbs_mod.platform;

import net.minecraft.world.item.CreativeModeTab;

public final class CreativeTabs
{
    private CreativeTabs()
    {}

    public static CreativeModeTab.Builder builder()
    {
        return CreativeModeTab.builder(CreativeModeTab.Row.TOP, 7);
    }
}

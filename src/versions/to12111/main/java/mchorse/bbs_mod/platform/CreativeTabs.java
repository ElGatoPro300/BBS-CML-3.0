package mchorse.bbs_mod.platform;

import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;

import net.minecraft.world.item.CreativeModeTab;

public final class CreativeTabs
{
    private CreativeTabs()
    {}

    public static CreativeModeTab.Builder builder()
    {
        return FabricItemGroup.builder();
    }
}

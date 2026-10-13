package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.adapter.hud.HotbarItems;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;

/** Resolves registry-dependent components such as potion effects and enchantments in the active world. */
public final class HotbarClientItems
{
    private HotbarClientItems()
    {}

    public static String encode(ItemStack stack)
    {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? HotbarItems.encode(stack) : HotbarItems.encode(stack, client.level.registryAccess());
    }

    public static ItemStack decode(String data)
    {
        Minecraft client = Minecraft.getInstance();
        return client.level == null ? HotbarItems.decode(data) : HotbarItems.decode(data, client.level.registryAccess());
    }
}

package mchorse.bbs_mod.client.hud;

import mchorse.bbs_mod.api.adapter.hud.HotbarItems;

import net.minecraft.client.MinecraftClient;
import net.minecraft.item.ItemStack;

/** Resolves registry-dependent components such as potion effects and enchantments in the active world. */
public final class HotbarClientItems
{
    private HotbarClientItems()
    {}

    public static String encode(ItemStack stack)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? HotbarItems.encode(stack) : HotbarItems.encode(stack, client.world.getRegistryManager());
    }

    public static ItemStack decode(String data)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.world == null ? HotbarItems.decode(data) : HotbarItems.decode(data, client.world.getRegistryManager());
    }
}

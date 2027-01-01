package mchorse.bbs_mod.client.renderer.item;

import mchorse.bbs_mod.platform.Ids;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What counts as a fishing rod, the ones of other mods included. */
public final class FishingRods
{
    /** The shared tag of the mod loaders for rods. */
    private static final TagKey<Item> COMMON = TagKey.create(Registries.ITEM, Ids.of("c", "tools/fishing_rod"));
    /** What the enchantments for rods take, in the versions of the game that say it with a tag. */
    private static final TagKey<Item> ENCHANTABLE = TagKey.create(Registries.ITEM, Ids.of("minecraft", "enchantable/fishing"));

    private FishingRods()
    {}

    /** @return whether the item is a rod of the game, by its class, or says it is one by its tags */
    public static boolean is(ItemStack stack)
    {
        return stack.getItem() instanceof FishingRodItem || stack.is(COMMON) || stack.is(ENCHANTABLE);
    }
}

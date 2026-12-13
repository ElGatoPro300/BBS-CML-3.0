package mchorse.bbs_mod.client.renderer.item;

import net.minecraft.item.FishingRodItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

/** What counts as a fishing rod, the ones of other mods included. */
public final class FishingRods
{
    /** The shared tag of the mod loaders for rods. */
    private static final TagKey<Item> COMMON = TagKey.of(RegistryKeys.ITEM, Identifier.of("c", "tools/fishing_rod"));

    private FishingRods()
    {}

    /** @return whether the item is a rod of the game, by its class, or says it is one by its tags */
    public static boolean is(ItemStack stack)
    {
        return stack.getItem() instanceof FishingRodItem || stack.isIn(COMMON) || stack.isIn(ItemTags.FISHING_ENCHANTABLE);
    }
}

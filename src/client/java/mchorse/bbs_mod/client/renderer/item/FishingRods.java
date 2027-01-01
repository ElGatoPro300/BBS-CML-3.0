package mchorse.bbs_mod.client.renderer.item;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.FishingRodItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What counts as a fishing rod, the ones of other mods included. */
public final class FishingRods
{
    /** The shared tag of the mod loaders for rods. */
    private static final TagKey<Item> COMMON = TagKey.create(Registries.ITEM, ResourceLocation.tryBuild("c", "tools/fishing_rod"));

    private FishingRods()
    {}

    /** @return whether the item is a rod of the game, by its class, or says it is one by its tags */
    public static boolean is(ItemStack stack)
    {
        return stack.getItem() instanceof FishingRodItem || stack.is(COMMON);
    }

    /** The same for an item alone, which is what the game 1.20.4 asks for the model predicates of an item. */
    public static boolean is(Item item)
    {
        return item instanceof FishingRodItem || item.getDefaultInstance().is(COMMON);
    }
}

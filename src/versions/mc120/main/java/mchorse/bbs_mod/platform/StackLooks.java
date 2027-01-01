package mchorse.bbs_mod.platform;

import net.minecraft.world.item.ItemStack;

/** How the stacks of an item look, which their data says in another way in each version of the game. */
public final class StackLooks
{
    private StackLooks()
    {}

    public static void setCustomModel(ItemStack stack, int model)
    {
        stack.getOrCreateTag().putInt("CustomModelData", model);
    }

    public static void setPotionColor(ItemStack stack, int rgb)
    {
        stack.getOrCreateTag().putInt("CustomPotionColor", rgb);
    }

    public static void removePotionColor(ItemStack stack)
    {
        stack.removeTagKey("CustomPotionColor");
    }
}

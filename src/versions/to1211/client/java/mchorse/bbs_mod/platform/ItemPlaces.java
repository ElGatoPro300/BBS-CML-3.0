package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

import com.mojang.blaze3d.vertex.PoseStack;

/** How an item is held. */
public final class ItemPlaces
{
    private ItemPlaces()
    {}

    /** Moves the stack as the game does before it draws the item. */
    public static void apply(ItemStack item, ItemDisplayContext mode, boolean left, PoseStack stack)
    {
        Minecraft.getInstance().getItemRenderer().getModel(item, Minecraft.getInstance().level, null, 0).getTransforms().getTransform(mode).apply(left, stack);
    }
}

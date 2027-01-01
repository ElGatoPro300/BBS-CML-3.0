package mchorse.bbs_mod.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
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
        ItemStackRenderState state = new ItemStackRenderState();

        Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, item, mode, left, Minecraft.getInstance().level, null, 0);
        state.transform().apply(left, stack);
    }
}

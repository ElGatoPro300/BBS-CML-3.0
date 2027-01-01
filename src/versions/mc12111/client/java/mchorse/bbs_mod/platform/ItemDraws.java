package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.client.render.EntityPreviewRenderHelper;
import mchorse.bbs_mod.client.render.ItemRenderHelper;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.mojang.blaze3d.vertex.PoseStack;

/** Draws the items of the game. */
public final class ItemDraws
{
    private ItemDraws()
    {}

    public static void draw(LivingEntity holder, ItemStack stack, ItemDisplayContext mode, boolean left, PoseStack matrices, MultiBufferSource consumers, Level world, int light, int overlay)
    {
        ItemRenderHelper.renderItem(stack, mode, matrices, light, overlay, world, holder, true);
    }

    /** The same, written at once to what is given even where the game leaves its items in a queue. */
    public static void drawNow(LivingEntity holder, ItemStack stack, ItemDisplayContext mode, boolean left, PoseStack matrices, MultiBufferSource consumers, Level world, int light, int overlay)
    {
        EntityPreviewRenderHelper.renderTo(consumers, (queue) ->
        {
            ItemStackRenderState state = new ItemStackRenderState();

            Minecraft.getInstance().getItemModelResolver().updateForTopItem(state, stack, mode, world, holder, 0);
            state.submit(matrices, queue, light, overlay, 0);
        });
    }
}

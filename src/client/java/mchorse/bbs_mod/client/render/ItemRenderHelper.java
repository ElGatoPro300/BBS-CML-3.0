package mchorse.bbs_mod.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import com.mojang.blaze3d.vertex.PoseStack;

public class ItemRenderHelper
{
    public static void renderItem(ItemStack stack, ItemDisplayContext mode, PoseStack matrices, int light, int overlay, Level world, Object dummy, boolean flag)
    {
        if (stack == null || stack.isEmpty())
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ItemStackRenderState renderState = new ItemStackRenderState();
        mc.getItemModelResolver().updateForTopItem(renderState, stack, mode, world, dummy instanceof LivingEntity living ? living : null, 0);

        FormRenderCommands.get().render(queue -> renderState.submit(matrices, queue, light, overlay, 0));
    }
}

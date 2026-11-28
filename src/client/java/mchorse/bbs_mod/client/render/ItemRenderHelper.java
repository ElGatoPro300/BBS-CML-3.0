package mchorse.bbs_mod.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemRenderHelper
{
    public static void renderItem(ItemStack stack, ItemDisplayContext mode, MatrixStack matrices, int light, int overlay, World world, Object dummy, boolean flag)
    {
        if (stack == null || stack.isEmpty())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        ItemRenderState renderState = new ItemRenderState();
        mc.getItemModelManager().clearAndUpdate(renderState, stack, mode, world, dummy instanceof LivingEntity living ? living : null, 0);

        FormRenderCommands.get().render(queue -> renderState.render(matrices, queue, light, overlay, 0));
    }
}

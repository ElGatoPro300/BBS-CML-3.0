package mchorse.bbs_mod.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.world.World;

public class ItemRenderHelper
{
    private static final ItemRenderState renderState = new ItemRenderState();
    private static final OrderedRenderCommandQueueImpl commandQueue = new OrderedRenderCommandQueueImpl();
    private static final ModelCommandRenderer modelRenderer = new ModelCommandRenderer();

    public static void renderItem(ItemStack stack, ItemDisplayContext mode, MatrixStack matrices, int light, int overlay, World world, Object dummy, boolean flag)
    {
        if (stack == null || stack.isEmpty())
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        mc.getItemModelManager().clearAndUpdate(renderState, stack, mode, world, null, 0);

        commandQueue.clear();
        renderState.render(matrices, commandQueue, light, overlay, 0);
        modelRenderer.render(commandQueue.getBatchingQueue(0), mc.getBufferBuilders().getEntityVertexConsumers(), null, null);
    }
}

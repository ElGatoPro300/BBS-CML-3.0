package mchorse.bbs_mod.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;

public class EntityPreviewRenderHelper
{
    private static final CameraRenderState cameraRenderState = new CameraRenderState();
    private static final OrderedRenderCommandQueueImpl commandQueue = new OrderedRenderCommandQueueImpl();
    private static final ModelCommandRenderer modelRenderer = new ModelCommandRenderer();

    public static void renderEntity(Entity entity, MatrixStack matrices, float tickDelta)
    {
        if (entity == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        EntityRenderManager dispatcher = mc.getEntityRenderDispatcher();
        EntityRenderer renderer = dispatcher.getRenderer(entity);

        if (renderer != null)
        {
            EntityRenderState state = renderer.getAndUpdateRenderState(entity, tickDelta);

            commandQueue.clear();
            renderer.render(state, matrices, commandQueue, cameraRenderState);
            modelRenderer.render(commandQueue.getBatchingQueue(0), mc.getBufferBuilders().getEntityVertexConsumers(), null, null);
        }
    }
}

package mchorse.bbs_mod.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;

public class EntityPreviewRenderHelper
{
    public static void renderEntity(Entity entity, MatrixStack matrices, float tickDelta, int light)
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
            state.light = light;
            FormRenderCommands.get().render(queue -> renderer.render(state, matrices, queue, new CameraRenderState()));
        }
    }
}

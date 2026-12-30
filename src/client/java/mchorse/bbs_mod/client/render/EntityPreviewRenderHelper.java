package mchorse.bbs_mod.client.render;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.EntityRenderer;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.BufferAllocator;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.function.Consumer;

public class EntityPreviewRenderHelper
{
    /** Where what is being put in a queue is going to be written, or {@code null}. */
    private static VertexConsumerProvider currentTarget;

    public static VertexConsumerProvider getCurrentTarget()
    {
        return currentTarget;
    }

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

    public static void renderEntityTo(Entity entity, MatrixStack matrices, float tickDelta, int light, VertexConsumerProvider target)
    {
        if (entity == null || target == null)
        {
            return;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        EntityRenderManager manager = mc.getEntityRenderDispatcher();
        EntityRenderer renderer = manager.getRenderer(entity);

        if (renderer == null)
        {
            return;
        }

        EntityRenderState state = renderer.getAndUpdateRenderState(entity, tickDelta);

        state.light = light;

        renderTo(target, (queue) -> renderer.render(state, matrices, queue, new CameraRenderState()));
    }

    /** Runs now what is put in a queue of the game, and writes it to a target. */
    public static void renderTo(VertexConsumerProvider target, Consumer<OrderedRenderCommandQueue> draw)
    {
        MinecraftClient mc = MinecraftClient.getInstance();
        VertexConsumerProvider previous = currentTarget;
        VertexConsumerProvider.Immediate immediate = new VertexConsumerProvider.Immediate(new BufferAllocator(256), new Object2ObjectLinkedOpenHashMap<>())
        {
            @Override
            public VertexConsumer getBuffer(RenderLayer layer)
            {
                return target.getBuffer(layer);
            }

            @Override
            public void draw()
            {}
        };

        try (RenderDispatcher dispatcher = new RenderDispatcher(new OrderedRenderCommandQueueImpl(),
            mc.getBlockRenderManager(), immediate, mc.getAtlasManager(),
            mc.getBufferBuilders().getOutlineVertexConsumers(), mc.getBufferBuilders().getEffectVertexConsumers(), mc.textRenderer))
        {
            currentTarget = target;
            draw.accept(dispatcher.getQueue());
            dispatcher.render();
            dispatcher.endLayeredCustoms();
        }
        finally
        {
            currentTarget = previous;
        }
    }
}

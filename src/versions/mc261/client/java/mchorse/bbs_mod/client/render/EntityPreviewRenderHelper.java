package mchorse.bbs_mod.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import it.unimi.dsi.fastutil.objects.Object2ObjectLinkedOpenHashMap;

import java.util.function.Consumer;

public class EntityPreviewRenderHelper
{
    /** Where what is being put in a queue is going to be written, or {@code null}. */
    private static MultiBufferSource currentTarget;

    public static MultiBufferSource getCurrentTarget()
    {
        return currentTarget;
    }

    public static void renderEntity(Entity entity, PoseStack matrices, float tickDelta, int light)
    {
        if (entity == null)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher dispatcher = mc.getEntityRenderDispatcher();
        EntityRenderer renderer = dispatcher.getRenderer(entity);

        if (renderer != null)
        {
            EntityRenderState state = renderer.createRenderState(entity, tickDelta);
            state.lightCoords = light;
            FormRenderCommands.get().render(queue -> renderer.submit(state, matrices, queue, new CameraRenderState()));
        }
    }

    public static void renderEntityTo(Entity entity, PoseStack matrices, float tickDelta, int light, MultiBufferSource target)
    {
        if (entity == null || target == null)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher manager = mc.getEntityRenderDispatcher();
        EntityRenderer renderer = manager.getRenderer(entity);

        if (renderer == null)
        {
            return;
        }

        EntityRenderState state = renderer.createRenderState(entity, tickDelta);

        state.lightCoords = light;

        renderTo(target, (queue) -> renderer.submit(state, matrices, queue, new CameraRenderState()));
    }

    /** Runs now what is put in a queue of the game, and writes it to a target. */
    public static void renderTo(MultiBufferSource target, Consumer<SubmitNodeCollector> draw)
    {
        Minecraft mc = Minecraft.getInstance();
        MultiBufferSource previous = currentTarget;
        MultiBufferSource.BufferSource immediate = new MultiBufferSource.BufferSource(new ByteBufferBuilder(256), new Object2ObjectLinkedOpenHashMap<>())
        {
            @Override
            public VertexConsumer getBuffer(RenderType layer)
            {
                return target.getBuffer(layer);
            }

            @Override
            public void endBatch()
            {}
        };

        try (FeatureRenderDispatcher dispatcher = new FeatureRenderDispatcher(new SubmitNodeStorage(),
            mc.getModelManager(), immediate, mc.getAtlasManager(),
            mc.renderBuffers().outlineBufferSource(), mc.renderBuffers().crumblingBufferSource(), mc.font,
            mc.gameRenderer.getGameRenderState()))
        {
            currentTarget = target;
            draw.accept(dispatcher.getSubmitNodeStorage());
            dispatcher.renderAllFeatures();
            dispatcher.endFrame();
        }
        finally
        {
            currentTarget = previous;
        }
    }
}

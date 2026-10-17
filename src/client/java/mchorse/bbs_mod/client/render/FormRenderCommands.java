package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.WorldRenderScope;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.command.OrderedRenderCommandQueueImpl;
import net.minecraft.client.render.command.RenderDispatcher;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.systems.RenderSystem;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Owns reusable vanilla command dispatchers, including nested item forms. */
public final class FormRenderCommands implements AutoCloseable
{
    public interface Host
    {
        FormRenderCommands bbs$getFormCommands();
    }

    private final List<RenderDispatcher> dispatchers = new ArrayList<>();
    private HudGuiRenderer hudGui;
    private int depth;
    private int offscreenDepth;

    public static FormRenderCommands get()
    {
        return ((Host) MinecraftClient.getInstance().gameRenderer).bbs$getFormCommands();
    }

    public HudGuiRenderer getHudGui()
    {
        if (this.hudGui == null)
        {
            this.hudGui = new HudGuiRenderer();
        }
        return this.hudGui;
    }

    public static void collectItemBounds(Consumer<Vector3fc> consumer)
    {
        for (int x = 0; x <= 1; x++)
        {
            for (int y = 0; y <= 1; y++)
            {
                for (int z = 0; z <= 1; z++)
                {
                    consumer.accept(new Vector3f(x, y, z));
                }
            }
        }
    }

    public static void submitForm(OrderedRenderCommandQueue queue, Form form, IEntity entity, ItemDisplayContext mode,
        MatrixStack matrices, int light, int overlay, float transition)
    {
        queue.submitCustom(matrices, Draw.getPositionColorLayer(), (entry, vertices) ->
        {
            MatrixStack stack = new MatrixStack();
            stack.peek().getPositionMatrix().set(entry.getPositionMatrix());
            stack.peek().getNormalMatrix().set(entry.getNormalMatrix());
            try (WorldRenderScope scope = new WorldRenderScope(); RenderPassState.Depth depth = new RenderPassState.Depth())
            {
                /* Custom callbacks run before their layer applies its pipeline state. */
                depth.prepare();
                Runnable render = () -> FormUtilsClient.render(form, new FormRenderingContext()
                    .set(FormRenderType.fromModelMode(mode), entity, stack, light, overlay, transition)
                    .camera(MinecraftClient.getInstance().gameRenderer.getCamera()));
                if (mode == ItemDisplayContext.GUI)
                {
                    RenderSystem.getModelViewStack().pushMatrix().identity();
                    try
                    {
                        BBSRendering.renderOffscreen(render);
                    }
                    finally
                    {
                        RenderSystem.getModelViewStack().popMatrix();
                    }
                }
                else
                {
                    render.run();
                }
            }
        });
    }

    public boolean isOffscreen()
    {
        return this.offscreenDepth > 0;
    }

    public void renderOffscreen(Runnable render)
    {
        this.offscreenDepth++;
        try
        {
            render.run();
        }
        finally
        {
            this.offscreenDepth--;
        }
    }

    public void render(Consumer<OrderedRenderCommandQueueImpl> submit)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        if (this.depth == this.dispatchers.size())
        {
            this.dispatchers.add(new RenderDispatcher(new OrderedRenderCommandQueueImpl(),
                client.getBlockRenderManager(), FormUtilsClient.getProvider(), client.getAtlasManager(),
                client.getBufferBuilders().getOutlineVertexConsumers(), client.getBufferBuilders().getEffectVertexConsumers(), client.textRenderer));
        }

        RenderDispatcher dispatcher = this.dispatchers.get(this.depth++);
        try
        {
            submit.accept(dispatcher.getQueue());
            dispatcher.render();
            FormUtilsClient.getProvider().draw();
            dispatcher.endLayeredCustoms();
        }
        finally
        {
            dispatcher.getQueue().clear();
            this.depth--;
        }
    }

    @Override
    public void close()
    {
        for (RenderDispatcher dispatcher : this.dispatchers)
        {
            dispatcher.close();
        }
        this.dispatchers.clear();
        if (this.hudGui != null)
        {
            this.hudGui.close();
            this.hudGui = null;
        }
    }
}

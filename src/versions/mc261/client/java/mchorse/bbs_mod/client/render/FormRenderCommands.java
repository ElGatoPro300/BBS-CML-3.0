package mchorse.bbs_mod.client.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.hud.HudGuiRenderer;
import mchorse.bbs_mod.client.renderer.item.HeldItemTint;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.renderers.FormRenderType;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Draw;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.graphics.WorldRenderScope;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;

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

    private final List<FeatureRenderDispatcher> dispatchers = new ArrayList<>();
    private HudGuiRenderer hudGui;
    private int depth;
    private int offscreenDepth;

    public static FormRenderCommands get()
    {
        return ((Host) Minecraft.getInstance().gameRenderer).bbs$getFormCommands();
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
        /* Report oversized extents around the unit [0, 1] slot so 26.1's GuiItemRenderState
         * activates OversizedItemRenderer instead of clipping tall/wide forms to 16x16. */
        float[] xs = {-2F, 3F};
        float[] ys = {-2F, 4F};
        float[] zs = {-2F, 3F};

        for (float x : xs)
        {
            for (float y : ys)
            {
                for (float z : zs)
                {
                    consumer.accept(new Vector3f(x, y, z));
                }
            }
        }
    }

    public static void submitForm(SubmitNodeCollector queue, Form form, IEntity entity, ItemDisplayContext mode,
        PoseStack matrices, int light, int overlay, float transition)
    {
        /* Held by a form: the item takes its colour and opacity. It is drawn later, when the holder has already put its own away */
        int tint = HeldItemTint.argb();

        queue.submitCustomGeometry(matrices, Draw.getPositionColorLayer(), (entry, vertices) ->
        {
            PoseStack stack = new PoseStack();
            stack.last().pose().set(entry.pose());
            stack.last().normal().set(entry.normal());
            try (WorldRenderScope scope = new WorldRenderScope(); RenderPassState.Depth depth = new RenderPassState.Depth())
            {
                /* Custom callbacks run before their layer applies its pipeline state. */
                depth.prepare();
                Runnable render = () -> FormUtilsClient.render(form, new FormRenderingContext()
                    .set(FormRenderType.fromModelMode(mode), entity, stack, light, overlay, transition)
                    .camera(Minecraft.getInstance().gameRenderer.getMainCamera())
                    .color(tint));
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

    public void render(Consumer<SubmitNodeStorage> submit)
    {
        Minecraft client = Minecraft.getInstance();
        if (this.depth == this.dispatchers.size())
        {
            this.dispatchers.add(new FeatureRenderDispatcher(new SubmitNodeStorage(),
                client.getModelManager(), FormUtilsClient.getProvider(), client.getAtlasManager(),
                client.renderBuffers().outlineBufferSource(), client.renderBuffers().crumblingBufferSource(), client.font,
                client.gameRenderer.getGameRenderState()));
        }

        FeatureRenderDispatcher dispatcher = this.dispatchers.get(this.depth++);
        try
        {
            submit.accept(dispatcher.getSubmitNodeStorage());
            /* Callers change GL state directly; a repeated pipeline such as the shadow one
             * would otherwise keep that state and draw without its depth test. */
            RenderPassState.invalidateEncoderState();
            dispatcher.renderAllFeatures();
            FormUtilsClient.getProvider().endBatch();
            dispatcher.endFrame();
        }
        finally
        {
            dispatcher.getSubmitNodeStorage().clear();
            this.depth--;
        }
    }

    @Override
    public void close()
    {
        for (FeatureRenderDispatcher dispatcher : this.dispatchers)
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

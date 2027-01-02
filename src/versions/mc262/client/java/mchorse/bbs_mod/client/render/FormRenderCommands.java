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
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.world.item.ItemDisplayContext;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.systems.ScissorState;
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
    private final List<SubmitNodeStorage> storages = new ArrayList<>();
    /* Each nesting level stages its own vertices: the level's staged buffer is already
     * uploaded while BBS renders from inside the main frame (26.2). */
    private final List<RenderBuffers> buffers = new ArrayList<>();
    private HudGuiRenderer hudGui;
    private int depth;
    private int featureDepth;
    private int offscreenDepth;
    private MultiBufferSource targetOverride;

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
            /* World item callbacks run while the level prepares, before its main pass (26.2). */
            DeferredWorldDraws.run(stack, (replay) -> drawForm(form, entity, mode, replay, light, overlay, transition, tint));
        });
    }

    private static void drawForm(Form form, IEntity entity, ItemDisplayContext mode, PoseStack stack, int light, int overlay, float transition, int tint)
    {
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
    }

    private void recreateLevel(int level)
    {
        RenderBuffers renderBuffers = new RenderBuffers(0);

        this.dispatchers.get(level).close();
        this.buffers.get(level).close();
        this.buffers.set(level, renderBuffers);
        this.dispatchers.set(level, createDispatcher(renderBuffers));
    }

    private static FeatureRenderDispatcher createDispatcher(RenderBuffers renderBuffers)
    {
        Minecraft client = Minecraft.getInstance();

        return new FeatureRenderDispatcher(renderBuffers, client.getModelManager(), client.getAtlasManager(),
            client.font, client.gameRenderer.gameRenderState());
    }

    /** Whether a BBS feature dispatcher is executing, so vanilla features draw through the form provider. */
    public boolean isRenderingFeatures()
    {
        return this.featureDepth > 0;
    }

    /** Optional vertex target override for capture passes (outline hulls, mob recording). */
    public MultiBufferSource getTargetOverride()
    {
        return this.targetOverride;
    }

    public void renderTo(MultiBufferSource target, Consumer<SubmitNodeStorage> submit)
    {
        MultiBufferSource previous = this.targetOverride;
        this.targetOverride = target;

        try
        {
            this.render(submit);
        }
        finally
        {
            this.targetOverride = previous;
        }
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
        ScissorState scissor = RenderSystem.getScissorStateForRenderTypeDraws();

        /* Fully clipped (e.g. a scrolled-out list row); 26.2 render passes reject empty scissors. */
        if (scissor.enabled() && (scissor.width() <= 0 || scissor.height() <= 0))
        {
            return;
        }

        if (this.depth == this.dispatchers.size())
        {
            RenderBuffers renderBuffers = new RenderBuffers(0);

            this.buffers.add(renderBuffers);
            this.dispatchers.add(createDispatcher(renderBuffers));
            this.storages.add(new SubmitNodeStorage());
        }

        FeatureRenderDispatcher dispatcher = this.dispatchers.get(this.depth);
        RenderBuffers renderBuffers = this.buffers.get(this.depth);
        SubmitNodeStorage storage = this.storages.get(this.depth++);
        try
        {
            submit.accept(storage);
            /* Callers change GL state directly; a repeated pipeline such as the shadow one
             * would otherwise keep that state and draw without its depth test. */
            RenderPassState.invalidateEncoderState();
            this.featureDepth++;
            try
            {
                dispatcher.renderAllFeatures(storage);
            }
            catch (RuntimeException e)
            {
                /* An interrupted frame leaves vanilla's prepared frame open; replace this level's dispatcher. */
                this.recreateLevel(this.depth - 1);

                throw e;
            }
            finally
            {
                this.featureDepth--;
            }
            if (this.targetOverride == null)
            {
                FormUtilsClient.getProvider().endBatch();
            }
            renderBuffers.endFrame();
        }
        finally
        {
            storage.getSubmitsPerOrder().clear();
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
        for (RenderBuffers renderBuffers : this.buffers)
        {
            renderBuffers.close();
        }
        this.buffers.clear();
        for (SubmitNodeStorage storage : this.storages)
        {
            storage.getSubmitsPerOrder().clear();
        }
        this.storages.clear();
        if (this.hudGui != null)
        {
            this.hudGui.close();
            this.hudGui = null;
        }
    }
}

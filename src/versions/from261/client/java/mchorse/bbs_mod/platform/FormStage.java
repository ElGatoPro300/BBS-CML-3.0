package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.RenderPassState;
import mchorse.bbs_mod.mixin.client.GameRendererAccessor;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MatrixStackUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.fog.FogRenderer;

import org.joml.Matrix4f;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.systems.RenderSystem;

import java.util.function.BooleanSupplier;

/**
 * What surrounds the drawing of a form in the interface: its light, its depth and the state that is put back after it.
 *
 * <p>Here the interface is flat and is drawn later, so a form with depth is drawn over what there is already, with the place of the interface
 * in the view.</p>
 */
public final class FormStage
{
    private FormStage()
    {}

    /** @param deep whether the form is drawn with depth, and not with the pieces of the interface */
    public static void draw(UIContext context, int x1, int y1, int x2, int y2, boolean deep, Runnable form)
    {
        if (deep)
        {
            drawDeep(context, x1, y1, x2, y2, form);

            return;
        }

        try
        {
            form.run();
        }
        finally
        {
            BBSRendering.restoreGuiRenderState();
        }

        GuiDraws.separate(context.batcher);
    }

    private static void drawDeep(UIContext context, int x1, int y1, int x2, int y2, Runnable form)
    {
        GuiGraphicsExtractor graphics = context.batcher.getContext();

        GuiDraws.separate(context.batcher);

        graphics.enableScissor(x1, y1, x2, y2);
        context.batcher.applyScissor();
        RenderSystem.getModelViewStack().pushMatrix();
        RenderSystem.getModelViewStack().mul(GuiMatrices.matrix(graphics));

        try (RenderPassState state = new RenderPassState())
        {
            GlState.enableDepthTest();
            DepthConvention.depthCloserOrEqual();
            BBSRendering.setupGuiEntityDiffuseLighting();
            form.run();
        }
        finally
        {
            RenderSystem.getModelViewStack().popMatrix();
            graphics.disableScissor();
            BBSRendering.restoreGuiRenderState();
        }

        GuiDraws.separate(context.batcher);
    }

    /** Draws a form over the interface, when what is around it is drawn at last ({@link #afterHud}). */
    public static void overHud(UIContext context, Runnable form)
    {
        context.setTransition(FrameTime.partial());
        BBSRendering.renderOffscreen(form);
        context.render.executeRunnables();
    }

    /** Draws over what the game shows, once its interface is drawn: nothing has set its target, its projection or its fog. */
    public static void afterHud(Runnable draw)
    {
        Minecraft client = Minecraft.getInstance();
        int width = client.getWindow().getGuiScaledWidth();
        int height = client.getWindow().getGuiScaledHeight();

        BBSModClient.getTextures().getModelPreviews().beginFrame();

        try (RenderPassState state = new RenderPassState())
        {
            MatrixStackUtils.cacheMatrices();

            try
            {
                Framebuffer.bindMinecraft(client.getMainRenderTarget());
                BBSRendering.setProjectionMatrix(DepthConvention.ortho(new Matrix4f(), 0F, width, height, 0F, -1000F, 1000F), ProjectionType.ORTHOGRAPHIC);
                RenderSystem.setShaderFog(((GameRendererAccessor) client.gameRenderer).bbs$getFogRenderer().getBuffer(FogRenderer.FogMode.NONE));
                draw.run();
            }
            finally
            {
                MatrixStackUtils.restoreMatrices();
            }
        }
    }

    /** Draws the arm of a preview, which is not of the world. */
    public static boolean arm(FormRenderingContext context, BooleanSupplier arm)
    {
        boolean[] drawn = new boolean[1];

        context.ui = true;
        BBSRendering.renderOffscreen(() -> drawn[0] = arm.getAsBoolean());

        return drawn[0];
    }
}

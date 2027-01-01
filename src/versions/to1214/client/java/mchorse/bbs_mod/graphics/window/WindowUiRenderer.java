package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.platform.GuiMatrices;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;

/**
 * Native GUI submission for a shared detached menu.
 */
public final class WindowUiRenderer
{
    private WindowUiRenderer()
    {}

    public static void render(DetachedPanelMenu menu, WindowViewport viewport, RenderTarget target)
    {
        Minecraft client = Minecraft.getInstance();
        GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(client, client.renderBuffers().bufferSource());
        UIRenderingContext context = new UIRenderingContext(graphics);

        menu.context.setup(context);
        menu.context.setTransition(SceneRenderBackend.delta());
        menu.prepareFrame();
        menu.renderMenu(context, menu.context.mouseX, menu.context.mouseY);
        context.executeRunnables();
        graphics.flush();
    }

    public static PoseStack thumbnailStack(UIContext context)
    {
        return GuiMatrices.space(context.batcher.getContext());
    }

    public static PoseStack modelStack(UIModelRenderer renderer, UIContext context)
    {
        return GuiMatrices.space(context.batcher.getContext());
    }

    public static void shifted(UIContext context, Runnable render)
    {
        PoseStack stack = GuiMatrices.space(context.batcher.getContext());

        stack.pushPose();

        try
        {
            stack.translate(context.viewportStack.getShiftX(), context.viewportStack.getShiftY(), 0F);
            render.run();
        }
        finally
        {
            stack.popPose();
        }
    }

    public static void image(UIContext context, RenderTarget image, int x, int y, int w, int h)
    {
        context.batcher.texturedBox(image.getColorTextureId(), -1, x, y, w, h,
            0, image.height, image.width, 0, image.width, image.height);
    }

    public static void initialize(DetachedPanelMenu menu)
    {
        Minecraft client = Minecraft.getInstance();

        menu.context.setup(new UIRenderingContext(new GuiGraphicsExtractor(client, client.renderBuffers().bufferSource())));
    }
}

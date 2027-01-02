package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;

import org.joml.Matrix3x2fStack;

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
        GameRenderState gameState = client.gameRenderer.gameRenderState();
        GuiRenderState guiState = gameState.guiRenderState;
        WindowRenderState windowState = gameState.windowRenderState;
        int prevWidth = windowState.width;
        int prevHeight = windowState.height;
        int prevGuiScale = windowState.guiScale;
        GuiGraphicsExtractor graphics = new GuiGraphicsExtractor(client, guiState, viewport.width(), viewport.height());
        UIRenderingContext context = new UIRenderingContext(graphics);

        windowState.width = viewport.pixelWidth();
        windowState.height = viewport.pixelHeight();
        windowState.guiScale = Math.max(1, (int) Math.round(viewport.scale()));
        guiState.reset();

        try
        {
            menu.context.setup(context);
            menu.context.setTransition(SceneRenderBackend.delta());
            menu.prepareFrame();
            menu.renderMenu(context, menu.context.mouseX, menu.context.mouseY);
            context.executeRunnables();
        }
        finally
        {
            guiState.reset();
            windowState.width = prevWidth;
            windowState.height = prevHeight;
            windowState.guiScale = prevGuiScale;
        }
    }

    public static PoseStack thumbnailStack(UIContext context)
    {
        return new PoseStack();
    }

    public static PoseStack modelStack(UIModelRenderer renderer, UIContext context)
    {
        return new PoseStack();
    }

    public static void shifted(UIContext context, Runnable render)
    {
        Matrix3x2fStack stack = context.batcher.getContext().pose();

        stack.pushMatrix();

        try
        {
            stack.translate(context.viewportStack.getShiftX(), context.viewportStack.getShiftY());
            render.run();
        }
        finally
        {
            stack.popMatrix();
        }
    }

    public static void image(UIContext context, RenderTarget image, int x, int y, int w, int h)
    {
        if (image == null || image.getColorTextureView() == null)
        {
            return;
        }

        context.batcher.texturedBox(image.getColorTextureView(), -1, x, y, w, h,
            0, image.height, image.width, 0, image.width, image.height);
    }

    public static void initialize(DetachedPanelMenu menu)
    {
        Minecraft client = Minecraft.getInstance();

        menu.context.setup(new UIRenderingContext(new GuiGraphicsExtractor(client, new GuiRenderState(),
            client.getWindow().getGuiScaledWidth(), client.getWindow().getGuiScaledHeight())));
    }
}

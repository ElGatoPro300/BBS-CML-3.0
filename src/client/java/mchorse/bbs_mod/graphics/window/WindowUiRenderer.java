package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;
import mchorse.bbs_mod.ui.framework.elements.utils.UIModelRenderer;
import mchorse.bbs_mod.ui.windows.DetachedPanelMenu;
import mchorse.bbs_mod.utils.window.WindowViewport;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.render.state.GuiRenderState;
import net.minecraft.client.util.math.MatrixStack;

import org.joml.Matrix3x2fStack;

/**
 * Native GUI submission for a shared detached menu.
 */
public final class WindowUiRenderer
{
    private WindowUiRenderer()
    {}

    public static void render(DetachedPanelMenu menu, WindowViewport viewport, Framebuffer target)
    {
        MinecraftClient client = MinecraftClient.getInstance();
        GuiRenderState guiState = client.gameRenderer.guiState;
        DrawContext graphics = new DrawContext(client, guiState, viewport.width(), viewport.height());
        UIRenderingContext context = new UIRenderingContext(graphics);

        guiState.clear();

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
            guiState.clear();
        }
    }

    public static MatrixStack thumbnailStack(UIContext context)
    {
        return new MatrixStack();
    }

    public static MatrixStack modelStack(UIModelRenderer renderer, UIContext context)
    {
        return new MatrixStack();
    }

    public static void shifted(UIContext context, Runnable render)
    {
        Matrix3x2fStack stack = context.batcher.getContext().getMatrices();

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

    public static void image(UIContext context, Framebuffer image, int x, int y, int w, int h)
    {
        context.batcher.texturedBox(RenderBackend.colorTexture(image), -1, x, y, w, h,
            0, image.textureHeight, image.textureWidth, 0, image.textureWidth, image.textureHeight);
    }

    public static void initialize(DetachedPanelMenu menu)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        menu.context.setup(new UIRenderingContext(new DrawContext(client, new GuiRenderState(),
            client.getWindow().getScaledWidth(), client.getWindow().getScaledHeight())));
    }
}

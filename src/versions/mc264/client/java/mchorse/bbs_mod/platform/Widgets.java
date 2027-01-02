package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.ScreenMouseAccessor;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.toasts.TutorialToast;

/** Draws pieces of the interface of the game out of their screen. */
public final class Widgets
{
    private Widgets()
    {}

    public static void draw(Renderable widget, GuiGraphicsExtractor context, int mouseX, int mouseY)
    {
        int oldX = context.mouseX();
        int oldY = context.mouseY();
        ScreenMouseAccessor mouse = (ScreenMouseAccessor) context;

        mouse.bbs$setMouseX(mouseX);
        mouse.bbs$setMouseY(mouseY);

        try
        {
            widget.extractRenderState(context);
        }
        finally
        {
            mouse.bbs$setMouseX(oldX);
            mouse.bbs$setMouseY(oldY);
        }
    }

    public static void draw(TutorialToast.Icons icon, GuiGraphicsExtractor context, int x, int y)
    {
        icon.extractRenderState(context, x, y);
    }

    public static boolean isVisible(AbstractWidget widget)
    {
        return widget.isVisible();
    }
}

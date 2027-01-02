package mchorse.bbs_mod.platform;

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
        widget.extractRenderState(context, mouseX, mouseY, 0F);
    }

    public static void draw(TutorialToast.Icons icon, GuiGraphicsExtractor context, int x, int y)
    {
        icon.extractRenderState(context, x, y);
    }

    public static boolean isVisible(AbstractWidget widget)
    {
        return widget.visible;
    }
}

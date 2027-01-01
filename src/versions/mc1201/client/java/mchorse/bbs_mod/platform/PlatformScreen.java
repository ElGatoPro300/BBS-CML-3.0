package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen that draws all of itself, and is told of both scrolls. */
public abstract class PlatformScreen extends Screen
{
    private double horizontalScroll;

    protected PlatformScreen(Component title)
    {
        super(title);
    }

    protected abstract boolean onScroll(double mouseX, double mouseY, double horizontal, double vertical);

    /** The game only gives the vertical scroll to a screen: {@code MouseMixin} leaves the horizontal one here right before. */
    public void setHorizontal(double horizontal)
    {
        this.horizontalScroll = horizontal;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double vertical)
    {
        return this.onScroll(mouseX, mouseY, this.horizontalScroll, vertical);
    }

    @Override
    public void renderBackground(GuiGraphicsExtractor context)
    {}
}

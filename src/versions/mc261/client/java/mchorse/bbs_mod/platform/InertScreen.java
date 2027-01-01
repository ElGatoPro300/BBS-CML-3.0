package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A screen of which only what it draws matters. */
public abstract class InertScreen extends Screen
{
    protected InertScreen(Component title)
    {
        super(title);
    }

    protected abstract void onDraw(GuiGraphicsExtractor context);

    @Override
    public void extractRenderState(GuiGraphicsExtractor context, int mouseX, int mouseY, float delta)
    {
        this.onDraw(context);
    }
}

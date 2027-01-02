package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.ScreenMouseAccessor;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.BookSignScreen;
import net.minecraft.network.chat.Component;

/** The screens of the game, when the mod opens and draws them by itself. */
public final class Screens
{
    private Screens()
    {}

    public static void init(Screen screen, int width, int height)
    {
        screen.init(width, height);
    }

    public static void resize(Screen screen, int width, int height)
    {
        screen.resize(width, height);
    }

    public static void draw(Screen screen, GuiGraphicsExtractor context, int mouseX, int mouseY, float transition)
    {
        int oldX = context.mouseX();
        int oldY = context.mouseY();
        ScreenMouseAccessor mouse = (ScreenMouseAccessor) context;

        mouse.bbs$setMouseX(mouseX);
        mouse.bbs$setMouseY(mouseY);

        try
        {
            screen.extractRenderStateWithTooltipAndSubtitles(context);
        }
        finally
        {
            mouse.bbs$setMouseX(oldX);
            mouse.bbs$setMouseY(oldY);
        }
    }

    public static Component modeName(GameModeSwitcherScreen.GameModeIcon mode)
    {
        return mode.name;
    }

    /** Whether a book is being written or signed. */
    public static boolean isBook(Screen screen)
    {
        return screen instanceof BookEditScreen || screen instanceof BookSignScreen;
    }
}

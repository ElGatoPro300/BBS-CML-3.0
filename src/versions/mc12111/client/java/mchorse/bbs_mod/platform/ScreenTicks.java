package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovHorseScreenAccessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.world.entity.Entity;

/** The clocks of the screens whose picture moves, which a film puts where they were. */
public final class ScreenTicks
{
    private ScreenTicks()
    {}

    /** The animal that a screen of its bags shows. */
    public static Entity mount(Screen screen)
    {
        return ((PovHorseScreenAccessor) screen).bbs$getPovMount();
    }

    /** The pages are a field of the game, which has its own clock. */
    public static int book(BookEditScreen screen)
    {
        return 0;
    }

    public static void book(BookEditScreen screen, int ticks)
    {
    }
}

package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovBookEditAccessor;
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
        return ((PovHorseScreenAccessor) screen).bbs$getPovHorse();
    }

    /** The blink of the cursor of a book. */
    public static int book(BookEditScreen screen)
    {
        return ((PovBookEditAccessor) screen).bbs$getPovBookTicks();
    }

    public static void book(BookEditScreen screen, int ticks)
    {
        ((PovBookEditAccessor) screen).bbs$setPovBookTicks(ticks);
    }
}

package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;

/** The book of the screen of an enchanting table. */
public final class EnchantingBooks
{
    private EnchantingBooks()
    {}

    public static int ticks(EnchantmentScreen screen)
    {
        return screen.time;
    }

    public static void ticks(EnchantmentScreen screen, int ticks)
    {
        screen.time = ticks;
    }
}

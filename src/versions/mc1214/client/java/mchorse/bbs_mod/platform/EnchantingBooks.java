package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.screens.inventory.EnchantmentScreen;

/** The book of the screen of an enchanting table. */
public final class EnchantingBooks
{
    private EnchantingBooks()
    {}

    /** The screen does not count them anymore: what it shows does not depend on them. */
    public static int ticks(EnchantmentScreen screen)
    {
        return 0;
    }

    public static void ticks(EnchantmentScreen screen, int ticks)
    {}
}

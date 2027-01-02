package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;

import net.minecraft.client.gui.screens.inventory.MerchantScreen;

/** How far the list of the trades of a merchant is moved. */
public final class TradeScroll
{
    private TradeScroll()
    {}

    public static int get(MerchantScreen screen)
    {
        return ((PovMerchantScreenAccessor) screen).bbs$getPovTradeScroll();
    }

    public static void set(MerchantScreen screen, int scroll)
    {
        ((PovMerchantScreenAccessor) screen).bbs$setPovTradeScroll(scroll);
    }
}

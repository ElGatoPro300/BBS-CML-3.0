package mchorse.bbs_mod.platform;

import mchorse.bbs_mod.mixin.client.PovMerchantScreenAccessor;

import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

/** How far the list of the trades of a merchant is moved, in pixels. */
public final class TradeScroll
{
    private TradeScroll()
    {}

    public static int get(MerchantScreen screen)
    {
        ScrollableLayout area = ((PovMerchantScreenAccessor) screen).bbs$getPovTradeArea();

        return area == null ? 0 : (int) Math.round(area.getScrollAmount());
    }

    public static void set(MerchantScreen screen, int scroll)
    {
        ScrollableLayout area = ((PovMerchantScreenAccessor) screen).bbs$getPovTradeArea();

        if (area != null)
        {
            area.setScrollAmount(scroll);
        }
    }
}

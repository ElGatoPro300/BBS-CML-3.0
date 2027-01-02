package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.components.ScrollableLayout;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantScreen.class)
public interface PovMerchantScreenAccessor
{
    @Accessor("selectedOfferIndex")
    int bbs$getPovTrade();

    @Accessor("selectedOfferIndex")
    void bbs$setPovTrade(int index);

    @Accessor("tradeArea")
    ScrollableLayout bbs$getPovTradeArea();
}

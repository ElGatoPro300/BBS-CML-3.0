package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantScreen.class)
public interface PovMerchantScreenAccessor
{
    @Accessor("shopItem")
    int bbs$getPovTrade();

    @Accessor("shopItem")
    void bbs$setPovTrade(int index);

    @Accessor("scrollOff")
    int bbs$getPovTradeScroll();

    @Accessor("scrollOff")
    void bbs$setPovTradeScroll(int index);
}

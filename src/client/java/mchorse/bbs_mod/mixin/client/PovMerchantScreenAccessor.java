package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MerchantScreen.class)
public interface PovMerchantScreenAccessor
{
    @Accessor("selectedIndex")
    int bbs$getPovTrade();

    @Accessor("selectedIndex")
    void bbs$setPovTrade(int index);

    @Accessor("indexStartOffset")
    int bbs$getPovTradeScroll();

    @Accessor("indexStartOffset")
    void bbs$setPovTradeScroll(int index);
}

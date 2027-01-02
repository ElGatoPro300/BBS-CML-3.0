package mchorse.bbs_mod.mixin.client;

import net.minecraft.client.player.FirstPersonHandsAndItems;
import net.minecraft.world.item.ItemStack;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FirstPersonHandsAndItems.class)
public interface PovHeldItemAccessor
{
    @Accessor("mainHandItem")
    ItemStack bbs$getPovMainItem();

    @Accessor("offHandItem")
    ItemStack bbs$getPovOffItem();

    @Accessor("mainHandItem")
    void bbs$setPovMainItem(ItemStack stack);

    @Accessor("offHandItem")
    void bbs$setPovOffItem(ItemStack stack);

    @Accessor("mainHandHeight")
    float bbs$getPovMainEquip();

    @Accessor("offHandHeight")
    float bbs$getPovOffEquip();
}

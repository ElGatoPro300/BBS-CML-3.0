package mchorse.bbs_mod.mixin.client;

import net.minecraft.block.entity.ChestLidAnimator;
import net.minecraft.block.entity.EnderChestBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EnderChestBlockEntity.class)
public interface EnderChestBlockEntityAccessor
{
    @Accessor("lidAnimator")
    ChestLidAnimator bbs$getLidAnimator();
}

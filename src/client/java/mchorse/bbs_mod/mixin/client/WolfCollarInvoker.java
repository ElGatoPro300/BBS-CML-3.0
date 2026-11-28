package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.util.DyeColor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(WolfEntity.class)
public interface WolfCollarInvoker
{
    @Invoker("setCollarColor")
    void bbs$setCollarColor(DyeColor color);
}

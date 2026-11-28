package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.CatEntity;
import net.minecraft.util.DyeColor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CatEntity.class)
public interface CatCollarInvoker
{
    @Invoker("setCollarColor")
    void bbs$setCollarColor(DyeColor color);
}

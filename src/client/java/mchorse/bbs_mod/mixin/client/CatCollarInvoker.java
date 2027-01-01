package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.DyeColor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Cat.class)
public interface CatCollarInvoker
{
    @Invoker("setCollarColor")
    void bbs$setCollarColor(DyeColor color);
}

package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.item.DyeColor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Wolf.class)
public interface WolfCollarInvoker
{
    @Invoker("setCollarColor")
    void bbs$setCollarColor(DyeColor color);
}

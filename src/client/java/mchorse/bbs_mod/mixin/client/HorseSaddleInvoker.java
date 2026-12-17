package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.AbstractHorseEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractHorseEntity.class)
public interface HorseSaddleInvoker
{
    @Invoker("setHorseFlag")
    void bbs$setHorseFlag(int flag, boolean value);
}

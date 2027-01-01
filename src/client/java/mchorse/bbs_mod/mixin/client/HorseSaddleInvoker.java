package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.animal.equine.AbstractHorse;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractHorse.class)
public interface HorseSaddleInvoker
{
    @Invoker("setFlag")
    void bbs$setHorseFlag(int flag, boolean value);
}

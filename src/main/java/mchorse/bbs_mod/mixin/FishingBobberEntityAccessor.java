package mchorse.bbs_mod.mixin;

import net.minecraft.world.entity.projectile.FishingHook;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingHook.class)
public interface FishingBobberEntityAccessor
{
    @Accessor("luck")
    int bbs$getLuckBonus();

    @Accessor("lureSpeed")
    int bbs$getWaitTimeReductionTicks();
}

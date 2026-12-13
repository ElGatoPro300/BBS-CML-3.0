package mchorse.bbs_mod.mixin;

import net.minecraft.entity.projectile.FishingBobberEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(FishingBobberEntity.class)
public interface FishingBobberEntityAccessor
{
    @Accessor("caughtFish")
    boolean bbs$isCaughtFish();

    @Accessor("luckOfTheSeaLevel")
    int bbs$getLuckBonus();

    @Accessor("lureLevel")
    int bbs$getLureLevel();
}

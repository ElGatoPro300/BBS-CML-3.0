package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.passive.SheepEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SheepEntity.class)
public interface SheepAnimationAccessor
{
    @Accessor("eatGrassTimer")
    int bbs$getEatingTimer();

    @Accessor("eatGrassTimer")
    void bbs$setEatingTimer(int timer);
}

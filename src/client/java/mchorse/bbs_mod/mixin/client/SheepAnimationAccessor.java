package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.animal.sheep.Sheep;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Sheep.class)
public interface SheepAnimationAccessor
{
    @Accessor("eatAnimationTick")
    int bbs$getEatingTimer();

    @Accessor("eatAnimationTick")
    void bbs$setEatingTimer(int timer);
}

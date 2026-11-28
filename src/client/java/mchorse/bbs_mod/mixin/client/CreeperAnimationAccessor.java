package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.data.TrackedData;
import net.minecraft.entity.mob.CreeperEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(CreeperEntity.class)
public interface CreeperAnimationAccessor
{
    @Accessor("CHARGED")
    static TrackedData<Boolean> bbs$getCharged()
    {
        throw new AssertionError();
    }

    @Accessor("lastFuseTime")
    int bbs$getLastFuseTime();

    @Accessor("lastFuseTime")
    void bbs$setLastFuseTime(int time);

    @Accessor("currentFuseTime")
    int bbs$getCurrentFuseTime();

    @Accessor("currentFuseTime")
    void bbs$setCurrentFuseTime(int time);

    @Accessor("fuseTime")
    int bbs$getFuseTime();
}

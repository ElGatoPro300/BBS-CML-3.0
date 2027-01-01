package mchorse.bbs_mod.mixin.client;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.monster.Creeper;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Creeper.class)
public interface CreeperAnimationAccessor
{
    @Accessor("DATA_IS_POWERED")
    static EntityDataAccessor<Boolean> bbs$getCharged()
    {
        throw new AssertionError();
    }

    @Accessor("oldSwell")
    int bbs$getLastFuseTime();

    @Accessor("oldSwell")
    void bbs$setLastFuseTime(int time);

    @Accessor("swell")
    int bbs$getCurrentFuseTime();

    @Accessor("swell")
    void bbs$setCurrentFuseTime(int time);

    @Accessor("maxSwell")
    int bbs$getFuseTime();
}

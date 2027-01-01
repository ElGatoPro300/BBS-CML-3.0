package mchorse.bbs_mod.mixin;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The synced data a living entity gives its potion swirls from: the blended color of its particles, and whether they are all ambient. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
    @Accessor("DATA_EFFECT_COLOR_ID")
    static EntityDataAccessor<Integer> bbs$getPotionSwirlsColor()
    {
        throw new AssertionError();
    }

    @Accessor("DATA_EFFECT_AMBIENCE_ID")
    static EntityDataAccessor<Boolean> bbs$getPotionSwirlsAmbient()
    {
        throw new AssertionError();
    }
}

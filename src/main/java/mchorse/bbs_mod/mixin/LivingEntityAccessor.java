package mchorse.bbs_mod.mixin;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The synced data a living entity gives its potion swirls from: the effects of its particles, and whether they are all ambient. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
    @Accessor("DATA_EFFECT_PARTICLES")
    static EntityDataAccessor<List<ParticleOptions>> bbs$getPotionSwirls()
    {
        throw new AssertionError();
    }

    @Accessor("DATA_EFFECT_AMBIENCE_ID")
    static EntityDataAccessor<Boolean> bbs$getPotionSwirlsAmbient()
    {
        throw new AssertionError();
    }
}

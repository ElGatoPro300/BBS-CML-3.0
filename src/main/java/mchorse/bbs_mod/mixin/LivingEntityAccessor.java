package mchorse.bbs_mod.mixin;

import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Synced potion swirls and hand-swing / flag invokers for {@link LivingEntity}. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
    @Invoker("getCurrentSwingDuration")
    int bbs$getHandSwingDuration();

    @Invoker("setLivingEntityFlag")
    void invokeSetLivingFlag(int mask, boolean value);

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

package mchorse.bbs_mod.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/** Synced potion swirls and hand-swing / flag invokers for {@link LivingEntity}. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
    @Invoker("getHandSwingDuration")
    int bbs$getHandSwingDuration();

    @Invoker("setLivingFlag")
    void invokeSetLivingFlag(int mask, boolean value);

    @Accessor("POTION_SWIRLS")
    static TrackedData<List<ParticleEffect>> bbs$getPotionSwirls()
    {
        throw new AssertionError();
    }

    @Accessor("POTION_SWIRLS_AMBIENT")
    static TrackedData<Boolean> bbs$getPotionSwirlsAmbient()
    {
        throw new AssertionError();
    }
}

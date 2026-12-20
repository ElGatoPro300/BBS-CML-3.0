package mchorse.bbs_mod.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.List;

/** The synced data a living entity gives its potion swirls from: the effects of its particles, and whether they are all ambient. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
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

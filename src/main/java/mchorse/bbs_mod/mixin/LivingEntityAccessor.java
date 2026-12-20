package mchorse.bbs_mod.mixin;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.data.TrackedData;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The synced data a living entity gives its potion swirls from: the blended color of its particles, and whether they are all ambient. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor
{
    @Accessor("POTION_SWIRLS_COLOR")
    static TrackedData<Integer> bbs$getPotionSwirlsColor()
    {
        throw new AssertionError();
    }

    @Accessor("POTION_SWIRLS_AMBIENT")
    static TrackedData<Boolean> bbs$getPotionSwirlsAmbient()
    {
        throw new AssertionError();
    }
}

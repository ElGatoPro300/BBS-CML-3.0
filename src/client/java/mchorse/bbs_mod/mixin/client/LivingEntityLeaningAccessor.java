package mchorse.bbs_mod.mixin.client;

import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityLeaningAccessor
{
    @Accessor("leaningPitch")
    float bbs$getLeaningPitch();

    @Accessor("leaningPitch")
    void bbs$setLeaningPitch(float pitch);

    @Accessor("lastLeaningPitch")
    float bbs$getLastLeaningPitch();

    @Accessor("lastLeaningPitch")
    void bbs$setLastLeaningPitch(float pitch);
}

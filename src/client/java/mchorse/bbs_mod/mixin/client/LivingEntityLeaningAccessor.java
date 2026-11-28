package mchorse.bbs_mod.mixin.client;

import net.minecraft.world.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LivingEntity.class)
public interface LivingEntityLeaningAccessor
{
    @Accessor("swimAmount")
    float bbs$getLeaningPitch();

    @Accessor("swimAmount")
    void bbs$setLeaningPitch(float pitch);

    @Accessor("swimAmountO")
    float bbs$getLastLeaningPitch();

    @Accessor("swimAmountO")
    void bbs$setLastLeaningPitch(float pitch);
}

package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.ParticleOrigin;

import net.minecraft.entity.LivingEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the particles an entity makes from its potion effects, so what a take records of them is not recorded twice. */
@Mixin(LivingEntity.class)
public abstract class LivingEntitySwirlsMixin
{
    @Inject(method = "tickStatusEffects", at = @At("HEAD"))
    private void bbs$enterSwirls(CallbackInfo info)
    {
        LivingEntity entity = (LivingEntity) (Object) this;

        if (entity.getEntityWorld().isClient())
        {
            ParticleOrigin.enterSwirls(entity);
        }
    }

    @Inject(method = "tickStatusEffects", at = @At("RETURN"))
    private void bbs$exitSwirls(CallbackInfo info)
    {
        ParticleOrigin.exitSwirls();
    }
}

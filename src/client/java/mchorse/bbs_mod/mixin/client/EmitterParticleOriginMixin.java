package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.ParticleOrigin;

import net.minecraft.client.particle.TrackingEmitter;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Marks the particles an emitter makes in its tick as the ones of its entity, so what a take records of the emitter is not recorded again. */
@Mixin(TrackingEmitter.class)
public abstract class EmitterParticleOriginMixin
{
    @Shadow
    @Final
    private Entity entity;

    @Inject(method = "tick", at = @At("HEAD"))
    private void bbs$enterEmitter(CallbackInfo info)
    {
        ParticleOrigin.enterEmitter(this.entity);
    }

    @Inject(method = "tick", at = @At("RETURN"))
    private void bbs$exitEmitter(CallbackInfo info)
    {
        ParticleOrigin.exitEmitter();
    }
}

package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.film.capture.MobCaptureHooks;

import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Tells the take of the emitters the game starts on an entity (the totem, a critical hit): what it records is the emitter, not each particle. */
@Mixin(ParticleEngine.class)
public class EmitterCaptureMixin
{
    /** An emitter with no age of its own lives this long, as the game gives it. */
    private static final int DEFAULT_AGE = 3;

    @Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;)V", at = @At("HEAD"))
    private void bbs$noteEmitter(Entity entity, ParticleOptions effect, CallbackInfo info)
    {
        MobCaptureHooks.noteEmitter(entity, effect, DEFAULT_AGE);
    }

    @Inject(method = "createTrackingEmitter(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/core/particles/ParticleOptions;I)V", at = @At("HEAD"))
    private void bbs$noteEmitterWithAge(Entity entity, ParticleOptions effect, int age, CallbackInfo info)
    {
        MobCaptureHooks.noteEmitter(entity, effect, age);
    }
}

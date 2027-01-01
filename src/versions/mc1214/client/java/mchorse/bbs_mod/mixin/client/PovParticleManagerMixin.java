package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovParticleCaptureHooks;
import mchorse.bbs_mod.forms.particles.IsolatedParticleRenderer;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleOptions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleEngine.class)
public class PovParticleManagerMixin
{
    @Inject(method = "render(Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)V", at = @At("TAIL"))
    private void bbs$filmParticles(Camera camera, float transition, MultiBufferSource.BufferSource consumers, CallbackInfo info)
    {
        if (!VanillaParticleScope.active() && !BBSRendering.isIrisShadowPass() && BBSModClient.getFilms() != null)
        {
            BBSModClient.getFilms().renderPovParticles((particles, delta, pov) -> ((IsolatedParticleRenderer) this).bbs$renderIsolated(particles, Minecraft.getInstance().gameRenderer.lightTexture(), camera, delta, pov), transition);
        }
    }

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void bbs$blockChildEmission(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> info)
    {
        if (VanillaParticleScope.active())
        {
            info.setReturnValue(null);
        }
    }

    @Inject(method = "createParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("RETURN"))
    private void bbs$captureEmission(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> info)
    {
        if (!VanillaParticleScope.active() && info.getReturnValue() != null)
        {
            PovParticleCaptureHooks.record(effect, info.getReturnValue(), x, y, z, vx, vy, vz);
        }
    }

    @Inject(method = "add(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$blockDirectChild(Particle particle, CallbackInfo info)
    {
        if (VanillaParticleScope.active())
        {
            info.cancel();
        }
    }
}

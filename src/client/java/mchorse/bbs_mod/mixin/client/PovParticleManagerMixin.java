package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.film.pov.PovParticleCaptureHooks;
import mchorse.bbs_mod.forms.particles.VanillaParticleScope;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ParticleManager.class)
public class PovParticleManagerMixin
{
    @Inject(method = "renderParticles", at = @At("TAIL"))
    private void bbs$filmParticles(MatrixStack matrices, VertexConsumerProvider.Immediate consumers, LightmapTextureManager lightmap, Camera camera, float transition, CallbackInfo info)
    {
        if (!VanillaParticleScope.active() && !BBSRendering.isIrisShadowPass() && BBSModClient.getFilms() != null)
        {
            BBSModClient.getFilms().renderPovParticles(lightmap, camera, transition);
        }
    }

    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("HEAD"), cancellable = true)
    private void bbs$blockChildEmission(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> info)
    {
        if (VanillaParticleScope.active())
        {
            info.setReturnValue(null);
        }
    }

    @Inject(method = "addParticle(Lnet/minecraft/particle/ParticleEffect;DDDDDD)Lnet/minecraft/client/particle/Particle;", at = @At("RETURN"))
    private void bbs$captureEmission(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz, CallbackInfoReturnable<Particle> info)
    {
        if (!VanillaParticleScope.active() && info.getReturnValue() != null)
        {
            PovParticleCaptureHooks.record(effect, info.getReturnValue(), x, y, z, vx, vy, vz);
        }
    }

    @Inject(method = "addParticle(Lnet/minecraft/client/particle/Particle;)V", at = @At("HEAD"), cancellable = true)
    private void bbs$blockDirectChild(Particle particle, CallbackInfo info)
    {
        if (VanillaParticleScope.active())
        {
            info.cancel();
        }
    }
}

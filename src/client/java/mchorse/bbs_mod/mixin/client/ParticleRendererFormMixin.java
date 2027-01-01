package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.FilmParticleScope;
import mchorse.bbs_mod.forms.particles.ManagedVanillaParticle;
import mchorse.bbs_mod.forms.particles.VanillaParticleEmitter;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

@Mixin(ParticleRenderer.class)
public abstract class ParticleRendererFormMixin
{
    @WrapOperation(method = "tickParticle", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/particle/Particle;tick()V"))
    private void bbs$tickOwned(Particle particle, Operation<Void> original)
    {
        VanillaParticleEmitter emitter = ((ManagedVanillaParticle) particle).bbs$getEmitter();

        if (emitter == null || emitter.shouldTick(particle))
        {
            if (emitter != null)
            {
                ((ManagedVanillaParticle) particle).bbs$restoreColor();
            }

            /* What it makes is also of the film */
            try (FilmParticleScope scope = FilmParticleScope.of((ManagedVanillaParticle) particle))
            {
                original.call(particle);
            }

            if (emitter != null)
            {
                ((ManagedVanillaParticle) particle).bbs$saveColor();
                emitter.applyColor(particle);
            }
        }
    }
}

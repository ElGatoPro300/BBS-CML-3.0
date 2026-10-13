package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.core.particles.ParticleOptions;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ParticleEngine.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory
{
    @Invoker("makeParticle")
    public abstract Particle bbs$createParticle(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz);
}

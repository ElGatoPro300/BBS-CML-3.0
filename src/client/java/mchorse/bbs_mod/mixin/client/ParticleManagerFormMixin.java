package mchorse.bbs_mod.mixin.client;

import mchorse.bbs_mod.forms.particles.VanillaParticleFactory;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleManager;
import net.minecraft.particle.ParticleEffect;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ParticleManager.class)
public abstract class ParticleManagerFormMixin implements VanillaParticleFactory
{
    @Invoker("createParticle")
    public abstract Particle bbs$createParticle(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz);
}

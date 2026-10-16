package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.particle.Particle;
import net.minecraft.particle.ParticleEffect;

public interface VanillaParticleFactory
{
    Particle bbs$createParticle(ParticleEffect effect, double x, double y, double z, double vx, double vy, double vz);
}

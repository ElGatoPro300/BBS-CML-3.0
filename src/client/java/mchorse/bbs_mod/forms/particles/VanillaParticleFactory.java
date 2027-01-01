package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.particle.Particle;
import net.minecraft.core.particles.ParticleOptions;

public interface VanillaParticleFactory
{
    Particle bbs$createParticle(ParticleOptions effect, double x, double y, double z, double vx, double vy, double vz);
}

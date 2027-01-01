package mchorse.bbs_mod.film;

import net.minecraft.client.particle.Particle;

import java.util.List;

/** Takes the particles that a film shows in a frame, to draw them with the ones of the world. */
@FunctionalInterface
public interface FilmParticleOutput
{
    /** @param pov whether they are the ones of the pov clips, which keep their own color and depth */
    void take(List<Particle> particles, float transition, boolean pov);
}

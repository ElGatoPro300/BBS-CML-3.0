package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.Camera;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.LightTexture;

import java.util.List;

/** A host that draws the particles by itself, which the game stopped doing with its light in 1.21.9. */
public interface IsolatedParticleRenderer extends IsolatedParticleHost
{
    void bbs$renderIsolated(List<Particle> particles, LightTexture lightmap, Camera camera, float transition, boolean translucent);
}

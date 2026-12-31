package mchorse.bbs_mod.forms.particles;

import net.minecraft.client.particle.Particle;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.LightmapTextureManager;

import java.util.List;

/** Renderer-instance scope, never a static active-particle flag. */
public interface IsolatedParticleHost
{
    VanillaParticleScope bbs$getParticleScope();

    void bbs$setParticleScope(VanillaParticleScope scope);

    boolean bbs$isInFilm();

    void bbs$moveFilmDepth(int change);

    void bbs$renderIsolated(List<Particle> particles, LightmapTextureManager lightmap, Camera camera, float transition, boolean translucent);
}

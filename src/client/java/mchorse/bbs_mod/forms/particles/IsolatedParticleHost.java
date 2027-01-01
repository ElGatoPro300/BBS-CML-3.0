package mchorse.bbs_mod.forms.particles;

/** Renderer-instance scope, never a static active-particle flag. */
public interface IsolatedParticleHost
{
    VanillaParticleScope bbs$getParticleScope();

    void bbs$setParticleScope(VanillaParticleScope scope);

    boolean bbs$isInFilm();

    void bbs$moveFilmDepth(int change);
}

package mchorse.bbs_mod.forms.particles;

/** Per-particle ownership; vanilla world particles retain their usual lifecycle. */
public interface ManagedVanillaParticle
{
    VanillaParticleEmitter bbs$getEmitter();

    void bbs$setEmitter(VanillaParticleEmitter emitter);

    void bbs$saveColor();

    void bbs$restoreColor();

    void bbs$setCollision(boolean collision);

    void bbs$tint(float red, float green, float blue, float alpha);
}

package mchorse.bbs_mod.forms.particles;

/** Per-particle ownership; vanilla world particles retain their usual lifecycle. */
public interface ManagedVanillaParticle
{
    VanillaParticleEmitter bbs$getEmitter();

    void bbs$setEmitter(VanillaParticleEmitter emitter);

    void bbs$saveColor();

    void bbs$restoreColor();

    void bbs$setCollision(boolean collision);

    /** Whether a bubble leaves out the water rule of its class, as the ones of a fishing line do. */
    boolean bbs$isFreeOfWater();

    void bbs$freeFromWater();

    void bbs$tint(float red, float green, float blue, float alpha);
}

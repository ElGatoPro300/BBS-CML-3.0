package mchorse.bbs_mod.forms.particles;

/** Per-particle ownership; vanilla world particles retain their usual lifecycle. */
public interface ManagedVanillaParticle
{
    VanillaParticleEmitter bbs$getEmitter();

    void bbs$setEmitter(VanillaParticleEmitter emitter);

    /** Whether a film made it, and not the world. */
    boolean bbs$isOfFilm();

    void bbs$setOfFilm();

    void bbs$saveColor();

    void bbs$restoreColor();

    void bbs$setCollision(boolean collision);

    /** Whether a bubble leaves out the water rule of its class, as the ones of a fishing line do. */
    boolean bbs$isFreeOfWater();

    void bbs$freeFromWater();

    void bbs$tint(float red, float green, float blue, float alpha);

    /** The colour the particle has before any effect of ours: what the game gave it, as it changes while it lives. */
    float bbs$baseRed();

    float bbs$baseGreen();

    float bbs$baseBlue();

    float bbs$baseAlpha();

    /** The ticks the particle has lived. */
    int bbs$getAge();

    /** Sets the colour the particle is drawn with, which {@link #bbs$restoreColor()} puts back to the base one. */
    void bbs$setColor(float red, float green, float blue, float alpha);
}

package mchorse.bbs_mod.modifiers.particleeffects;

/**
 * Every parameter of a Particle effects modifier at one tick, after the keys and the rules. Pure Java.
 *
 * @param burst   one emission when {@code count} goes above 0, instead of one every {@code frequency} ticks
 * @param ownArea whether the area is the one of the modifier, not the hitbox of the form
 * @param shape   one of the {@code SHAPE_*} constants of {@code VanillaParticleForm}
 * @param areaX   the half extent of the area, in blocks
 * @param seed    what the particles of this modifier start their random from
 */
public record ParticleEffectsSettings(
    String particle, String arguments, boolean burst, int count, int frequency, float chance,
    boolean ownArea, int shape, float radius, float areaX, float areaY, float areaZ,
    float offsetX, float offsetY, float offsetZ, float velocityX, float velocityY, float velocityZ, float scatter, int seed)
{}

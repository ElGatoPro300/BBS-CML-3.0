package mchorse.bbs_mod.particles.emission;

/**
 * What one particle emitter is, with no game classes: the effect as the stored id and arguments, where and how
 * it gives particles off, and when. The modifier, the Particle group and the capture all describe their emitters with
 * it. Pure Java.
 *
 * @param shape     one of the {@code SHAPE_*} constants of {@code VanillaParticleForm}
 * @param radius    the size of a sphere, ring or cone, and of a box that has no half extent
 * @param areaX     the half extent of a box or point, in blocks; 0 uses the radius for a box
 * @param velocityX the push of every particle, before the scatter
 * @param scatterX  how far the push of each particle goes from {@code velocityX}, either way
 * @param burst     one emission at the start tick only, instead of one every {@code frequency} ticks
 * @param count     the particles of one emission
 * @param frequency the ticks between two emissions of a continuous emitter, at least 1
 * @param chance    the chance each emission happens, from 0 to 1
 * @param startTick the first tick the emitter gives particles off
 * @param seed      what every random of the emitter comes from
 */
public record ParticleEmitterSpec(
    String particle, String arguments,
    int shape, float radius, boolean shell, float areaX, float areaY, float areaZ,
    float velocityX, float velocityY, float velocityZ, float scatterX, float scatterY, float scatterZ,
    boolean burst, int count, int frequency, float chance, int startTick, long seed)
{
    public static final String DEFAULT_PARTICLE = "minecraft:flame";

    public ParticleEmitterSpec
    {
        particle = particle == null || particle.isBlank() ? DEFAULT_PARTICLE : particle;
        arguments = arguments == null ? "" : arguments;
        radius = Math.max(0F, radius);
        count = Math.max(0, count);
        frequency = Math.max(1, frequency);
        chance = Math.max(0F, Math.min(1F, chance));
    }

    /** @return the same emitter with another seed, so two places of one modifier do not give the same particles */
    public ParticleEmitterSpec withSeed(long seed)
    {
        return new ParticleEmitterSpec(this.particle, this.arguments, this.shape, this.radius, this.shell, this.areaX, this.areaY, this.areaZ,
            this.velocityX, this.velocityY, this.velocityZ, this.scatterX, this.scatterY, this.scatterZ,
            this.burst, this.count, this.frequency, this.chance, this.startTick, seed);
    }
}

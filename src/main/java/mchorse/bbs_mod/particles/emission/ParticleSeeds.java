package mchorse.bbs_mod.particles.emission;

/**
 * The seeds of the particles of a film. A seed is scrambled before it is used, because the Java random gives nearly
 * the same first number for two seeds that are close, and the seeds of two ticks are. Pure Java.
 */
public final class ParticleSeeds
{
    private static final long MIX = 0x9E3779B97F4A7C15L;

    private ParticleSeeds()
    {}

    /** @return the seed of one tick of something that has {@code seed} */
    public static long tick(long seed, int tick)
    {
        return scramble(seed * MIX ^ tick);
    }

    public static long scramble(long seed)
    {
        long value = (seed ^ seed >>> 30) * 0xBF58476D1CE4E5B9L;

        value = (value ^ value >>> 27) * 0x94D049BB133111EBL;

        return value ^ value >>> 31;
    }
}

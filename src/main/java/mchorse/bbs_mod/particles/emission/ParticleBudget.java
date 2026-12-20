package mchorse.bbs_mod.particles.emission;

/**
 * How many particles one set may hold. A particle that does not fit is refused and counted, never dropped without a
 * trace: the owner asks {@link #takeWarning()} to tell the user. Pure Java.
 */
public final class ParticleBudget
{
    public static final int DEFAULT_LIMIT = 32768;

    private final int limit;
    private int refused;
    private boolean warned;

    public ParticleBudget(int limit)
    {
        this.limit = Math.max(1, limit);
    }

    public int getLimit()
    {
        return this.limit;
    }

    /** @return how many particles were refused since the last reset */
    public int getRefused()
    {
        return this.refused;
    }

    /** @return whether one more particle fits among the {@code alive} ones; a refusal is counted */
    public boolean allows(int alive)
    {
        if (alive < this.limit)
        {
            return true;
        }

        this.refused += 1;

        return false;
    }

    /** @return {@code true} once after the first refusal, until {@link #reset()} */
    public boolean takeWarning()
    {
        if (this.refused > 0 && !this.warned)
        {
            this.warned = true;

            return true;
        }

        return false;
    }

    public void reset()
    {
        this.refused = 0;
        this.warned = false;
    }
}

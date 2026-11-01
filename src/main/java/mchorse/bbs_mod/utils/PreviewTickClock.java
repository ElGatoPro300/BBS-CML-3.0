package mchorse.bbs_mod.utils;

/** Fixed 20 Hz preview simulation with smooth interpolation, independent of a paused world. */
public final class PreviewTickClock
{
    private static final long STEP_NANOS = 50_000_000L;
    private static final long MAX_GAP_NANOS = STEP_NANOS * 10L;
    private long previous;
    private long remainder;
    private boolean initialized;

    public void reset()
    {
        this.initialized = false;
        this.remainder = 0L;
    }

    public int advance(long now)
    {
        if (!this.initialized)
        {
            this.previous = now;
            this.initialized = true;
            return 0;
        }
        long elapsed = now - this.previous;
        this.previous = now;
        if (elapsed < 0L || elapsed > MAX_GAP_NANOS)
        {
            /* Resume a hidden preview without simulating its time off screen. */
            this.remainder = 0L;
            return 0;
        }
        this.remainder += elapsed;
        int ticks = (int) (this.remainder / STEP_NANOS);
        this.remainder %= STEP_NANOS;
        return ticks;
    }

    public float getTransition()
    {
        return this.remainder / (float) STEP_NANOS;
    }
}

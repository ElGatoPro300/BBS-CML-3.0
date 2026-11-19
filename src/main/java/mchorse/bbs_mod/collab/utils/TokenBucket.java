package mchorse.bbs_mod.collab.utils;

/**
 * Pure Java leaky-bucket byte rate limiter shared by server egress and client upload pacing.
 */
public final class TokenBucket
{
    private long bytesPerSecond;
    private long burstBytes;
    private long nextFreeNs;

    public TokenBucket(long bytesPerSecond)
    {
        this.setRate(bytesPerSecond);
    }

    /**
     * Configures the sustained throughput limit in bytes/sec ({@code <= 0} disables pacing).
     */
    public synchronized void setRate(long bytesPerSecond)
    {
        this.bytesPerSecond = Math.max(0L, bytesPerSecond);
        this.burstBytes = this.bytesPerSecond / 2L;
        this.nextFreeNs = 0L;
    }

    public synchronized long getRate()
    {
        return this.bytesPerSecond;
    }

    /**
     * Reserves {@code bytes} and returns how many nanoseconds the caller should sleep beforehand.
     */
    public synchronized long reserve(int bytes)
    {
        if (this.bytesPerSecond <= 0L || bytes <= 0)
        {
            return 0L;
        }

        long now = System.nanoTime();
        long minFloor = now - (this.burstBytes * 1_000_000_000L) / this.bytesPerSecond;

        if (this.nextFreeNs < minFloor)
        {
            this.nextFreeNs = minFloor;
        }

        long waitNs = Math.max(0L, this.nextFreeNs - now);
        long costNs = (bytes * 1_000_000_000L) / this.bytesPerSecond;

        this.nextFreeNs += Math.max(1L, costNs);

        return waitNs;
    }

    public synchronized void reset()
    {
        this.nextFreeNs = 0L;
    }
}

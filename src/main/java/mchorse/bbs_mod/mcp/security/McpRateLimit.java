package mchorse.bbs_mod.mcp.security;

import java.util.function.LongSupplier;

/** Lets a number of calls through every second, so a client in a loop does not freeze the game. */
public final class McpRateLimit
{
    private static final long WINDOW = 1000000000L;

    private final int calls;
    private final LongSupplier clock;

    private long start;
    private int used;

    /** @param clock nanoseconds that only go forward, such as {@link System#nanoTime()} */
    public McpRateLimit(int calls, LongSupplier clock)
    {
        this.calls = calls;
        this.clock = clock;
        this.start = clock.getAsLong();
    }

    public synchronized boolean tryAcquire()
    {
        long now = this.clock.getAsLong();

        if (now - this.start >= WINDOW)
        {
            this.start = now;
            this.used = 0;
        }

        if (this.used >= this.calls)
        {
            return false;
        }

        this.used += 1;

        return true;
    }
}

package mchorse.bbs_mod.ui.input;

/**
 * Repeats a held input the way a keyboard does: a pause first, then a steady pace.
 */
public final class KeyRepeat
{
    public static final long DELAY_MS = 400L;
    public static final long INTERVAL_MS = 60L;

    private long next = -1L;

    public void start(long nowMs)
    {
        this.next = nowMs + DELAY_MS;
    }

    public void stop()
    {
        this.next = -1L;
    }

    /** @return whether a repeat is due; a long frame yields a single one instead of a burst */
    public boolean poll(long nowMs)
    {
        if (this.next < 0L || nowMs < this.next)
        {
            return false;
        }

        this.next = nowMs + INTERVAL_MS;

        return true;
    }
}

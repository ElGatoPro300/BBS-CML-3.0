package mchorse.bbs_mod.modifiers.trail;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Which copies of a generator have an animator variant of their own (a copy whose config of actions differs from the original's, see
 * {@code CopyAnimatorVariants}). A copy keeps its place while it is drawn: it is admitted while there is room under the cap, the first
 * ones to differ being the ones that get one, and it leaves when it is released (it stopped differing) or when it has not been drawn for
 * more than the grace period (it is hidden or gone). Time is a clock the caller advances, so it is plain data and has no engine types.
 *
 * @param <K> the identity of a copy (the path of its indices through the generators)
 */
public final class CopyVariantRoster<K>
{
    private final int cap;
    private final long grace;
    private final Map<K, Long> seen = new LinkedHashMap<>();

    /**
     * @param cap   the most variants at once; copies past it keep the baked pose of the original
     * @param grace ticks a copy may go undrawn before it loses its place
     */
    public CopyVariantRoster(int cap, long grace)
    {
        this.cap = Math.max(0, cap);
        this.grace = Math.max(0L, grace);
    }

    /** Marks the copy as drawn at {@code clock}; whether it has a place (it already had one, or there was room). */
    public boolean admit(K key, long clock)
    {
        if (!this.seen.containsKey(key) && this.seen.size() >= this.cap)
        {
            return false;
        }

        this.seen.put(key, clock);

        return true;
    }

    /** The copy stopped differing: it gives its place back. Whether it had one. */
    public boolean release(K key)
    {
        return this.seen.remove(key) != null;
    }

    /** Takes away the places of the copies not drawn for more than the grace period; the ones that left. */
    public List<K> expire(long clock)
    {
        List<K> gone = new ArrayList<>();

        for (Map.Entry<K, Long> entry : this.seen.entrySet())
        {
            if (clock - entry.getValue() > this.grace)
            {
                gone.add(entry.getKey());
            }
        }

        gone.forEach(this.seen::remove);

        return gone;
    }

    public boolean has(K key)
    {
        return this.seen.containsKey(key);
    }

    public int size()
    {
        return this.seen.size();
    }

    public void clear()
    {
        this.seen.clear();
    }
}

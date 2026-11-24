package mchorse.bbs_mod.modifiers.trail;

import java.util.Arrays;

/**
 * Final evaluated state of the form, one per tick, for the ticks that were
 * actually played in order. The recorded range is always <em>contiguous</em>:
 * recording a tick that is not the next one (a jump, a rewind, a restart) drops
 * what was there, because the states between would be missing. Bounded to a
 * window of ticks (the oldest are dropped). One per form instance; not
 * thread-safe. Zero-UI.
 */
public final class TrailHistory<S>
{
    private Object[] ring;
    private int capacity;
    private int lo;
    private int hi;
    private boolean empty = true;

    /**
     * @param window how many ticks back the history must reach
     */
    public TrailHistory(int window)
    {
        this.capacity = Math.max(2, window + 2);
        this.ring = new Object[this.capacity];
    }

    /** Grows (never shrinks) the window; the recorded states are kept. */
    public void ensureWindow(int window)
    {
        int wanted = Math.max(2, window + 2);

        if (wanted <= this.capacity)
        {
            return;
        }

        Object[] next = new Object[wanted];

        if (!this.empty)
        {
            for (int tick = this.lo; tick <= this.hi; tick++)
            {
                next[Math.floorMod(tick, wanted)] = this.ring[Math.floorMod(tick, this.capacity)];
            }
        }

        this.ring = next;
        this.capacity = wanted;
    }

    /**
     * Records the state of {@code tick}. The next tick extends the range; the
     * same tick replaces its state; anything else restarts the range here.
     */
    public void record(int tick, S state)
    {
        if (this.empty || tick < this.lo || tick > this.hi + 1)
        {
            this.clear();
            this.lo = tick;
            this.hi = tick;
            this.empty = false;
        }
        else if (tick == this.hi + 1)
        {
            this.hi = tick;
        }

        this.ring[Math.floorMod(tick, this.capacity)] = state;

        if (this.hi - this.lo + 1 > this.capacity)
        {
            this.lo = this.hi - this.capacity + 1;
        }
    }

    public void clear()
    {
        Arrays.fill(this.ring, null);
        this.empty = true;
    }

    public boolean isEmpty()
    {
        return this.empty;
    }

    /** First recorded tick (only meaningful when not empty). */
    public int lo()
    {
        return this.lo;
    }

    /** Last recorded tick (only meaningful when not empty). */
    public int hi()
    {
        return this.hi;
    }

    /** Whether {@code time} lies inside the recorded range (both neighbouring ticks are there). */
    public boolean covers(double time)
    {
        return !this.empty && Math.floor(time) >= this.lo && Math.ceil(time) <= this.hi;
    }

    /**
     * State at {@code time}, interpolated between the two neighbouring ticks;
     * {@code null} when {@link #covers} is false.
     */
    @SuppressWarnings("unchecked")
    public S sample(double time, IStateBlend<S> blend)
    {
        if (!this.covers(time))
        {
            return null;
        }

        int a = (int) Math.floor(time);
        int b = (int) Math.ceil(time);
        S first = (S) this.ring[Math.floorMod(a, this.capacity)];

        if (a == b)
        {
            return first;
        }

        S second = (S) this.ring[Math.floorMod(b, this.capacity)];

        return blend.blend(first, second, time - a);
    }
}

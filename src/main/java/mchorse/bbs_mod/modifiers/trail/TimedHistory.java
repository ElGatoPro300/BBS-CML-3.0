package mchorse.bbs_mod.modifiers.trail;

import java.util.ArrayList;
import java.util.List;

/**
 * States recorded at arbitrary, increasing times (one per rendered frame, not
 * one per tick), for hosts whose evaluation happens at fractional times. The
 * range is contiguous: a rewind, or a gap longer than {@code maxGap}, restarts
 * it (the states in between are unknown). Bounded to a window of time and a
 * number of samples, so it never grows. Memory only. Not thread-safe. Zero-UI.
 */
public final class TimedHistory<S>
{
    private record Entry<S>(double time, S state)
    {
    }

    private static final double EPSILON = 1.0E-6D;
    /** A step back in time of at most this many ticks (pausing mid-tick drops the partial tick) re-records the present: it is not a rewind. */
    private static final double SMALL_REWIND = 1D;

    private final List<Entry<S>> entries = new ArrayList<>();
    private final double maxGap;
    private final int maxSamples;
    private double window;

    /**
     * @param window     how far back, in ticks, the history must reach
     * @param maxGap     longest time between two samples that is still one range
     * @param maxSamples hard cap of stored samples
     */
    public TimedHistory(double window, double maxGap, int maxSamples)
    {
        this.window = Math.max(0D, window);
        this.maxGap = Math.max(EPSILON, maxGap);
        this.maxSamples = Math.max(2, maxSamples);
    }

    /** Grows (never shrinks) the window. */
    public void ensureWindow(double window)
    {
        this.window = Math.max(this.window, window);
    }

    public void record(double time, S state)
    {
        if (!this.entries.isEmpty())
        {
            Entry<S> last = this.entries.get(this.entries.size() - 1);

            if (time < last.time - EPSILON && last.time - time <= SMALL_REWIND)
            {
                /* The time went back within the same tick (a paused film shows the tick without its partial part): keep the past
                 * and drop only the samples that are now in the future, so the copies of a Trail keep their poses */
                while (!this.entries.isEmpty() && this.entries.get(this.entries.size() - 1).time > time + EPSILON)
                {
                    this.entries.remove(this.entries.size() - 1);
                }
            }
            else if (time < last.time - EPSILON || time - last.time > this.maxGap)
            {
                this.entries.clear();
            }

            if (!this.entries.isEmpty() && Math.abs(time - this.entries.get(this.entries.size() - 1).time) <= EPSILON)
            {
                this.entries.set(this.entries.size() - 1, new Entry<>(time, state));

                return;
            }
        }

        this.entries.add(new Entry<>(time, state));

        /* Keep the sample at or before the oldest time that must stay reachable. */
        while (this.entries.size() > 2 && this.entries.get(1).time <= time - this.window)
        {
            this.entries.remove(0);
        }

        while (this.entries.size() > this.maxSamples)
        {
            this.entries.remove(0);
        }
    }

    public boolean isEmpty()
    {
        return this.entries.isEmpty();
    }

    public int size()
    {
        return this.entries.size();
    }

    public double firstTime()
    {
        return this.entries.isEmpty() ? Double.NaN : this.entries.get(0).time;
    }

    public double lastTime()
    {
        return this.entries.isEmpty() ? Double.NaN : this.entries.get(this.entries.size() - 1).time;
    }

    public void clear()
    {
        this.entries.clear();
    }

    /** Whether the range would reach back to {@code start} after recording {@code next}: it goes on from the last sample and is long enough. */
    public boolean reaches(double start, double next)
    {
        if (this.entries.isEmpty())
        {
            return start >= next - EPSILON;
        }

        double ahead = next - this.lastTime();

        return ahead >= -SMALL_REWIND && ahead <= this.maxGap && this.firstTime() <= start + EPSILON;
    }

    /** Whether from the sample at or before {@code start} up to {@code next}, that is about to be recorded, no two samples are further apart than {@code gap}. */
    public boolean isClose(double start, double next, double gap)
    {
        double after = next;

        for (int i = this.entries.size() - 1; i >= 0 && after > start + EPSILON; i--)
        {
            double time = this.entries.get(i).time;

            /* The ones after it are about to be forgotten: the time went back */
            if (time > next + EPSILON)
            {
                continue;
            }

            if (after - time > gap)
            {
                return false;
            }

            after = time;
        }

        return true;
    }

    public boolean covers(double time)
    {
        return !this.entries.isEmpty() && time >= this.firstTime() - EPSILON && time <= this.lastTime() + EPSILON;
    }

    /**
     * Same as {@link #sample}, but a time after the newest sample by no more than {@code tolerance} gets the newest sample: the
     * present of a frame that has not recorded yet (the copies are drawn before the original, which records) reads the previous one.
     */
    public S sampleOrLatest(double time, IStateBlend<S> blend, double tolerance)
    {
        S state = this.sample(time, blend);

        if (state != null || this.entries.isEmpty())
        {
            return state;
        }

        double last = this.lastTime();

        return time > last && time - last <= tolerance ? this.sample(last, blend) : null;
    }

    /** State at {@code time}, interpolated between the two samples around it; {@code null} when not covered. */
    public S sample(double time, IStateBlend<S> blend)
    {
        if (!this.covers(time))
        {
            return null;
        }

        int low = 0;
        int high = this.entries.size() - 1;

        while (high - low > 1)
        {
            int mid = (low + high) >>> 1;

            if (this.entries.get(mid).time <= time)
            {
                low = mid;
            }
            else
            {
                high = mid;
            }
        }

        Entry<S> a = this.entries.get(low);
        Entry<S> b = this.entries.get(high);

        if (low == high || b.time - a.time <= EPSILON)
        {
            return a.state;
        }

        double t = Math.max(0D, Math.min(1D, (time - a.time) / (b.time - a.time)));

        return t <= 0D ? a.state : (t >= 1D ? b.state : blend.blend(a.state, b.state, t));
    }
}

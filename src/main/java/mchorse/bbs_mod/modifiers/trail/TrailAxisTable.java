package mchorse.bbs_mod.modifiers.trail;

import java.util.Arrays;
import java.util.function.DoublePredicate;

/**
 * A {@link TrailAxis} tabulated at a fixed step from a start time: the
 * cumulative sum of increments (warped time or path length). Lookups
 * interpolate linearly; {@link #timeAt} bisects the non-decreasing table.
 * Steps can be appended one by one (live entities) or built over a range
 * where only the steps inside the active zones are computed (a Trail disabled
 * for a stretch of a film costs nothing there). Zero-UI.
 */
public final class TrailAxisTable implements TrailAxis
{
    /** The increment of the step {@code [time, time + step]}. */
    @FunctionalInterface
    public interface Increment
    {
        double of(double time, double step);
    }

    private final double start;
    private final double step;
    private double[] cumulative = new double[64];
    private int size = 1;

    public TrailAxisTable(double start, double step)
    {
        this.start = start;
        this.step = Math.max(1.0E-6D, step);
    }

    /**
     * @param active        whether the Trail is enabled at a time; the steps that start where it is not
     *                      are not computed and add {@code inactiveRate} per tick
     * @param inactiveRate  increment per tick outside the zones (1 for warped time, 0 for a path)
     */
    public static TrailAxisTable build(
        double start,
        double end,
        double step,
        DoublePredicate active,
        Increment whenActive,
        double inactiveRate
    )
    {
        TrailAxisTable table = new TrailAxisTable(start, step);
        double time = start;

        while (time < end)
        {
            table.append(active.test(time) ? whenActive.of(time, table.step) : inactiveRate * table.step);

            time += table.step;
        }

        return table;
    }

    public double getStart()
    {
        return this.start;
    }

    public double getStep()
    {
        return this.step;
    }

    /** Time covered by the table. */
    public double getEnd()
    {
        return this.start + (this.size - 1) * this.step;
    }

    public int getSteps()
    {
        return this.size - 1;
    }

    /** Adds the next step; negative increments are ignored so the axis stays monotonic. */
    public void append(double increment)
    {
        if (this.size == this.cumulative.length)
        {
            this.cumulative = Arrays.copyOf(this.cumulative, this.size * 2);
        }

        this.cumulative[this.size] = this.cumulative[this.size - 1] + Math.max(0D, increment);
        this.size += 1;
    }

    /** Forgets the steps after {@code time} (the film moved back, or the keys changed from there). */
    public void truncate(double time)
    {
        int keep = (int) Math.floor((time - this.start) / this.step) + 1;

        this.size = Math.max(1, Math.min(this.size, keep));
    }

    @Override
    public double value(double time)
    {
        double position = (time - this.start) / this.step;

        if (position <= 0D)
        {
            return 0D;
        }

        if (position >= this.size - 1)
        {
            return this.cumulative[this.size - 1];
        }

        int index = (int) Math.floor(position);
        double fraction = position - index;

        return this.cumulative[index] + (this.cumulative[index + 1] - this.cumulative[index]) * fraction;
    }

    @Override
    public double timeAt(double value, double notBefore, double now)
    {
        double low = Math.max(notBefore, this.start);
        double high = Math.min(now, this.getEnd());
        double epsilon = 1.0E-9D;

        if (low > high || value < this.value(low) - epsilon || value > this.value(high) + epsilon)
        {
            return Double.NaN;
        }

        if (value <= this.value(low))
        {
            return low;
        }

        /* Smallest index whose cumulative value reaches the target. */
        int lo = (int) Math.floor((low - this.start) / this.step);
        int hi = Math.min(this.size - 1, (int) Math.ceil((high - this.start) / this.step));

        while (lo < hi)
        {
            int mid = (lo + hi) >>> 1;

            if (this.cumulative[mid] >= value - epsilon)
            {
                hi = mid;
            }
            else
            {
                lo = mid + 1;
            }
        }

        if (lo == 0)
        {
            return Math.max(low, this.start);
        }

        double before = this.cumulative[lo - 1];
        double after = this.cumulative[lo];
        double fraction = after > before ? (value - before) / (after - before) : 1D;
        double time = this.start + (lo - 1 + Math.max(0D, Math.min(1D, fraction))) * this.step;

        return Math.max(low, Math.min(high, time));
    }
}

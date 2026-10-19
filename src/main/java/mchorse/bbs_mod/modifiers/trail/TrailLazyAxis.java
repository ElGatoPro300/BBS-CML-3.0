package mchorse.bbs_mod.modifiers.trail;

import java.util.function.DoublePredicate;

/**
 * A {@link TrailAxisTable} that grows on demand: the table is extended to the
 * time a query needs, step by step, computing only the steps inside the
 * active zones. Nothing is computed for the part of a film that is never
 * reached. Zero-UI.
 */
public final class TrailLazyAxis implements TrailAxis
{
    private final TrailAxisTable table;
    private final DoublePredicate active;
    private final TrailAxisTable.Increment increment;
    private final double inactiveRate;

    public TrailLazyAxis(double start, double step, DoublePredicate active, TrailAxisTable.Increment increment, double inactiveRate)
    {
        this.table = new TrailAxisTable(start, step);
        this.active = active;
        this.increment = increment;
        this.inactiveRate = inactiveRate;
    }

    public TrailAxisTable getTable()
    {
        return this.table;
    }

    /** Extends the table so that it covers {@code time}. */
    public void extendTo(double time)
    {
        double step = this.table.getStep();

        while (this.table.getEnd() < time)
        {
            double at = this.table.getEnd();

            this.table.append(this.active.test(at) ? this.increment.of(at, step) : this.inactiveRate * step);
        }
    }

    @Override
    public double value(double time)
    {
        this.extendTo(time + this.table.getStep());

        return this.table.value(time);
    }

    @Override
    public double timeAt(double value, double notBefore, double now)
    {
        this.extendTo(now + this.table.getStep());

        return this.table.timeAt(value, notBefore, now);
    }
}

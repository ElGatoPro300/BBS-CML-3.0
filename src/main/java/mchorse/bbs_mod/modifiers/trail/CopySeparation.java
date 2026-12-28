package mchorse.bbs_mod.modifiers.trail;

import java.util.Arrays;

/**
 * The most the copies of a generator get apart from each other, in blocks. They are apart in time, and where what they follow goes too fast for that they come closer: each tick of the way
 * counts as many times more as it goes over the limit. Zero-UI.
 */
public final class CopySeparation
{
    /** How many parts the time from one copy to the next is looked at in, and the shortest of them, in ticks. */
    private static final double PARTS = 16D;
    private static final double SHORTEST = 1D / 64D;
    /** How many times a part is halved to find where in it something was. */
    private static final int HALVES = 16;

    private final TrailAxis way;
    private final double most;

    /** What was worked out last: the ticks that count from a moment back, one number for each part. The copies of a generator share it. */
    private double tick = Double.NaN;
    private double step = Double.NaN;
    private double[] counted = new double[0];
    private int known;
    /** How many parts there are until something counts more than it lasts. */
    private int plain;

    /**
     * @param way  how far what they follow went, in blocks: only the way between two times counts
     * @param most above 0
     * @return {@code null} without a limit, or when the way is not known
     */
    public static CopySeparation of(TrailAxis way, double most)
    {
        return way == null || way == TrailLimbTravel.FAR || !(most > 0D) ? null : new CopySeparation(way, most);
    }

    private CopySeparation(TrailAxis way, double most)
    {
        this.way = way;
        this.most = most;
    }

    /**
     * @param tick the time the copies start from
     * @param lag  how far behind the copy is without a limit, in ticks
     * @param copy which one it is, from 1
     * @return how far behind it is with it: the same or less
     */
    public double within(double tick, double lag, int copy)
    {
        double step = lag / Math.max(1, copy);

        if (!(step > 0D))
        {
            return lag;
        }

        if (tick != this.tick || Math.abs(step - this.step) > 1.0E-9D * step)
        {
            this.tick = tick;
            this.step = step;
            this.known = 0;
            this.plain = 0;
        }

        double part = Math.max(SHORTEST, this.step / PARTS);
        int last = this.partOf(lag, part);

        if (last < this.plain)
        {
            return lag;
        }

        double before = last == 0 ? 0D : this.countedAt(last - 1, part);
        double rest = lag - before;

        return Math.min(lag, last * part + (this.countedAt(last, part) - before > part ? this.timeOf(rest * this.most / this.step, last * part, part) : rest));
    }

    /** @return the first part up to whose end that many ticks count, or more */
    private int partOf(double lag, double part)
    {
        if (this.known > 0 && this.counted[this.known - 1] >= lag)
        {
            /* What counts always grows: the copies after the first ones do not go through all of it again */
            int at = Arrays.binarySearch(this.counted, 0, this.known, lag);

            return at < 0 ? -at - 1 : at;
        }

        int last = this.known;

        while (this.countedAt(last, part) < lag)
        {
            last += 1;
        }

        return last;
    }

    /** @return how long before an age it takes to go some blocks, in ticks, inside of a part: several copies can be in the same one */
    private double timeOf(double blocks, double age, double part)
    {
        double from = this.way.value(this.tick - age);
        double low = 0D;
        double high = part;

        for (int i = 0; i < HALVES; i++)
        {
            double middle = (low + high) * 0.5D;

            if (from - this.way.value(this.tick - age - middle) < blocks)
            {
                low = middle;
            }
            else
            {
                high = middle;
            }
        }

        return high;
    }

    /** How many ticks count up to the end of a part. */
    private double countedAt(int index, double part)
    {
        for (; this.known <= index; this.known++)
        {
            if (this.known == this.counted.length)
            {
                this.counted = Arrays.copyOf(this.counted, Math.max(64, this.known * 2));
            }

            double went = this.way.value(this.tick - this.known * part) - this.way.value(this.tick - (this.known + 1) * part);
            double fast = went * this.step / this.most;
            double counts = fast > part ? fast : part;

            this.plain += this.plain == this.known && counts == part ? 1 : 0;
            this.counted[this.known] = (this.known == 0 ? 0D : this.counted[this.known - 1]) + counts;
        }

        return this.counted[index];
    }
}

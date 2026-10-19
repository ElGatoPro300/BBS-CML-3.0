package mchorse.bbs_mod.modifiers.trail;

/**
 * The monotonic axis a Trail spaces its copies on: plain time, warped time
 * (the integral of the keyed time density) or the length of the path the form
 * has travelled. Copies are placed at values of the axis and shown at the time
 * the axis reached them. Zero-UI.
 */
public interface TrailAxis
{
    /** Plain time: the axis value is the tick. */
    TrailAxis IDENTITY = new TrailAxis()
    {
        @Override
        public double value(double time)
        {
            return time;
        }

        @Override
        public double timeAt(double value, double notBefore, double now)
        {
            return value >= notBefore && value <= now ? value : Double.NaN;
        }

        @Override
        public double fallbackTime(double value, double now)
        {
            return value;
        }
    };

    /** Time scaled by a constant rate (a constant time density): the value is {@code rate * time}. */
    static TrailAxis scaled(double rate)
    {
        double r = Math.max(1.0E-3D, rate);

        return new TrailAxis()
        {
            @Override
            public double value(double time)
            {
                return time * r;
            }

            @Override
            public double timeAt(double value, double notBefore, double now)
            {
                double time = value / r;

                return time >= notBefore - 1.0E-9D && time <= now + 1.0E-9D ? time : Double.NaN;
            }
        };
    }

    /** Axis value at a time (non-decreasing). */
    double value(double time);

    /**
     * Earliest time in {@code [notBefore, now]} at which the axis reaches
     * {@code value} (the arrival, if the form stood still there), or
     * {@code NaN} when it never does in that range (the copy does not exist).
     */
    double timeAt(double value, double notBefore, double now);

    /** A time to report for a copy that does not exist, so contexts stay finite. */
    default double fallbackTime(double value, double now)
    {
        return now - (this.value(now) - value);
    }
}

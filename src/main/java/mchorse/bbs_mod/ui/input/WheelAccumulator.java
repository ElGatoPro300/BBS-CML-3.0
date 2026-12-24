package mchorse.bbs_mod.ui.input;

/**
 * Turns a continuous scroll speed into whole mouse wheel notches.
 *
 * <p>The editors treat every wheel event as a full notch, whatever its size, so an analog
 * source has to wait until it adds up to one. Only the dominant axis moves: a stick is never
 * perfectly straight and the timelines give the horizontal wheel priority over the zoom.</p>
 */
public final class WheelAccumulator
{
    private double x;
    private double y;

    public void reset()
    {
        this.x = 0D;
        this.y = 0D;
    }

    public void add(double x, double y)
    {
        if (Math.abs(x) > Math.abs(y))
        {
            this.x = this.accumulate(this.x, x);
            this.y = 0D;
        }
        else
        {
            this.x = 0D;
            this.y = this.accumulate(this.y, y);
        }
    }

    public int consumeX()
    {
        int notches = (int) this.x;

        this.x -= notches;

        return notches;
    }

    public int consumeY()
    {
        int notches = (int) this.y;

        this.y -= notches;

        return notches;
    }

    /** What was left over from the opposite direction would delay the first notch of the new one. */
    private double accumulate(double current, double delta)
    {
        return current * delta < 0D ? delta : current + delta;
    }
}

package mchorse.bbs_mod.utils.input;

/** Pointer deltas with a fresh baseline after capture, focus, or ownership changes. */
public class MouseLookTracker
{
    private boolean primed;
    private double lastX;
    private double lastY;
    private double deltaX;
    private double deltaY;

    public void reset()
    {
        this.primed = false;
        this.deltaX = this.deltaY = 0D;
    }

    public boolean sample(double x, double y)
    {
        boolean ready = this.primed;

        this.deltaX = ready ? x - this.lastX : 0D;
        this.deltaY = ready ? y - this.lastY : 0D;
        this.lastX = x;
        this.lastY = y;
        this.primed = true;

        return ready;
    }

    public double getDeltaX()
    {
        return this.deltaX;
    }

    public double getDeltaY()
    {
        return this.deltaY;
    }
}

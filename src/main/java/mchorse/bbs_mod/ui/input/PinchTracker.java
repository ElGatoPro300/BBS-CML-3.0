package mchorse.bbs_mod.ui.input;

/**
 * Tells whether two fingers are zooming or moving the surface under them. It is one or the other
 * until they are lifted, as doing both at once makes neither of them precise.
 */
public final class PinchTracker
{
    private static final float ZOOM_THRESHOLD = 12F;
    private static final float PAN_THRESHOLD = 8F;
    /** How much the distance grows for every notch of the wheel. */
    private static final double NOTCH_FACTOR = Math.log(1.12D);
    private static final float MIN_DISTANCE = 10F;

    public enum Mode
    {
        IDLE, UNDECIDED, ZOOM, PAN
    }

    private Mode mode = Mode.IDLE;
    private float startDistance;
    private float startX;
    private float startY;
    private float x;
    private float y;
    private float distance;
    /** Distance the notches that were given out reach to. */
    private double lastDistance;

    public void start(float x1, float y1, float x2, float y2)
    {
        this.mode = Mode.UNDECIDED;
        this.startDistance = getDistance(x1, y1, x2, y2);
        this.lastDistance = this.distance = this.startDistance;
        this.startX = this.x = (x1 + x2) / 2F;
        this.startY = this.y = (y1 + y2) / 2F;
    }

    public void stop()
    {
        this.mode = Mode.IDLE;
    }

    /** @return whether the mode has just been decided */
    public boolean update(float x1, float y1, float x2, float y2)
    {
        this.distance = getDistance(x1, y1, x2, y2);
        this.x = (x1 + x2) / 2F;
        this.y = (y1 + y2) / 2F;

        if (this.mode == Mode.UNDECIDED)
        {
            if (Math.abs(this.distance - this.startDistance) > ZOOM_THRESHOLD)
            {
                this.mode = Mode.ZOOM;
            }
            else if (Math.hypot(this.x - this.startX, this.y - this.startY) > PAN_THRESHOLD)
            {
                this.mode = Mode.PAN;
            }

            return this.mode != Mode.UNDECIDED;
        }

        return false;
    }

    /** @return notches of the wheel, positive to zoom in */
    public int consumeNotches()
    {
        int notches = (int) (Math.log(this.distance / this.lastDistance) / NOTCH_FACTOR);

        this.lastDistance *= Math.exp(notches * NOTCH_FACTOR);

        return notches;
    }

    public Mode getMode()
    {
        return this.mode;
    }

    /** Center of the fingers when they came down. */
    public int getStartX()
    {
        return (int) this.startX;
    }

    public int getStartY()
    {
        return (int) this.startY;
    }

    public int getX()
    {
        return (int) this.x;
    }

    public int getY()
    {
        return (int) this.y;
    }

    private static float getDistance(float x1, float y1, float x2, float y2)
    {
        return Math.max(MIN_DISTANCE, (float) Math.hypot(x2 - x1, y2 - y1));
    }
}

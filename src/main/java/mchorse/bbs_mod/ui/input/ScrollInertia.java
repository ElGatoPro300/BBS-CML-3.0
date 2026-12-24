package mchorse.bbs_mod.ui.input;

/**
 * Keeps a surface scrolling after the finger that was dragging it lets go.
 */
public final class ScrollInertia
{
    /** Seconds in which the speed falls to about a third. */
    private static final float DECAY = 0.325F;
    /** How fast the measured speed follows the finger. */
    private static final float SMOOTHING = 0.05F;
    private static final float MIN_START = 60F;
    private static final float MIN_SPEED = 15F;
    private static final float MAX_SPEED = 3000F;

    private float speedX;
    private float speedY;
    private float restX;
    private float restY;
    private boolean active;

    /** Measures the finger while it drags. */
    public void track(int dx, int dy, float seconds)
    {
        if (seconds <= 0F)
        {
            return;
        }

        float factor = 1F - (float) Math.exp(-seconds / SMOOTHING);

        this.speedX += (dx / seconds - this.speedX) * factor;
        this.speedY += (dy / seconds - this.speedY) * factor;
    }

    /** Goes on by itself, unless the finger had stopped before letting go. */
    public void start()
    {
        this.active = Math.hypot(this.speedX, this.speedY) >= MIN_START;
        this.speedX = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, this.speedX));
        this.speedY = Math.max(-MAX_SPEED, Math.min(MAX_SPEED, this.speedY));

        if (!this.active)
        {
            this.stop();
        }
    }

    public void stop()
    {
        this.active = false;
        this.speedX = this.speedY = 0F;
        this.restX = this.restY = 0F;
    }

    public boolean isActive()
    {
        return this.active;
    }

    public void update(float seconds)
    {
        if (!this.active)
        {
            return;
        }

        /* Integral of the decay, so the distance is the same with any frame rate */
        float distance = DECAY * (1F - (float) Math.exp(-seconds / DECAY));

        this.restX += this.speedX * distance;
        this.restY += this.speedY * distance;
        this.speedX *= (float) Math.exp(-seconds / DECAY);
        this.speedY *= (float) Math.exp(-seconds / DECAY);

        if (Math.hypot(this.speedX, this.speedY) < MIN_SPEED)
        {
            this.active = false;
        }
    }

    public int consumeX()
    {
        int value = (int) this.restX;

        this.restX -= value;

        return value;
    }

    public int consumeY()
    {
        int value = (int) this.restY;

        this.restY -= value;

        return value;
    }
}

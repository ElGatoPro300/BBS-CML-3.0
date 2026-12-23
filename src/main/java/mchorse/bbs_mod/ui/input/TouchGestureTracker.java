package mchorse.bbs_mod.ui.input;

/**
 * Tells what a finger is doing: a tap, a long press, scrolling a surface or dragging something.
 *
 * <p>Nothing is known when the finger comes down, so whoever uses it sends the click when the
 * gesture turns out to be one, and not before.</p>
 */
public final class TouchGestureTracker
{
    public static final long LONG_PRESS_MS = 450L;
    public static final long INDICATOR_DELAY_MS = 120L;
    public static final int DEADZONE_PX = 6;
    /** A drag that starts later than this is a hold and drag, not a scroll. */
    public static final long SCROLL_WINDOW_MS = 250L;

    public enum State
    {
        IDLE,
        HOLDING,
        LONG_PRESSED,
        SCROLLING,
        DRAGGING
    }

    private State state = State.IDLE;
    private TouchSurface surface = TouchSurface.EMPTY;
    private int startX;
    private int startY;
    private int lastX;
    private int lastY;
    private long pressTimeMs;
    private int scrollX;
    private int scrollY;

    public void press(int x, int y, long nowMs, TouchSurface surface)
    {
        this.state = State.HOLDING;
        this.surface = surface;
        this.startX = this.lastX = x;
        this.startY = this.lastY = y;
        this.pressTimeMs = nowMs;
        this.scrollX = this.scrollY = 0;
    }

    /** @return what the finger was doing; {@link State#HOLDING} is a tap */
    public State release()
    {
        State state = this.state;

        this.state = State.IDLE;
        this.scrollX = this.scrollY = 0;

        return state;
    }

    /** @return whether the state has just changed */
    public boolean update(int x, int y, long nowMs)
    {
        if (this.state == State.SCROLLING)
        {
            this.scrollX += x - this.lastX;
            this.scrollY += y - this.lastY;
            this.lastX = x;
            this.lastY = y;

            return false;
        }

        if (this.state != State.HOLDING)
        {
            return false;
        }

        int dx = x - this.startX;
        int dy = y - this.startY;

        if (dx * dx + dy * dy > DEADZONE_PX * DEADZONE_PX)
        {
            this.state = nowMs - this.pressTimeMs < SCROLL_WINDOW_MS && this.canScroll(dx, dy) ? State.SCROLLING : State.DRAGGING;
            this.lastX = x;
            this.lastY = y;

            return true;
        }

        if (nowMs - this.pressTimeMs >= LONG_PRESS_MS)
        {
            this.state = State.LONG_PRESSED;

            return true;
        }

        return false;
    }

    private boolean canScroll(int dx, int dy)
    {
        return this.surface == TouchSurface.SCROLL || (this.surface == TouchSurface.SCROLL_VERTICAL && Math.abs(dy) > Math.abs(dx));
    }

    public int consumeScrollX()
    {
        int value = this.scrollX;

        this.scrollX = 0;

        return value;
    }

    public int consumeScrollY()
    {
        int value = this.scrollY;

        this.scrollY = 0;

        return value;
    }

    /**
     * Progress in {@code [0, 1]} for rendering the long-press indicator.
     * Returns {@code 0} before {@link #INDICATOR_DELAY_MS} or outside {@link State#HOLDING}.
     */
    public float getLongPressProgress(long nowMs)
    {
        long elapsed = nowMs - this.pressTimeMs;

        if (this.state != State.HOLDING || elapsed < INDICATOR_DELAY_MS)
        {
            return 0F;
        }

        return Math.min(1F, (elapsed - INDICATOR_DELAY_MS) / (float) (LONG_PRESS_MS - INDICATOR_DELAY_MS));
    }

    public State getState()
    {
        return this.state;
    }

    public TouchSurface getSurface()
    {
        return this.surface;
    }

    public int getStartX()
    {
        return this.startX;
    }

    public int getStartY()
    {
        return this.startY;
    }
}

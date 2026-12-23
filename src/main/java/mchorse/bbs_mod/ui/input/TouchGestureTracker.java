package mchorse.bbs_mod.ui.input;

/**
 * Pure domain state machine for single-finger touch ergonomics:
 * - Long-press (within a small deadzone) converts into a right-click gesture.
 * - Dragging beyond the deadzone on a scrollable surface scrolls it by as many pixels.
 * - Dragging after a short hold is left to the surface, which may reorder its elements.
 * Zero Minecraft or GLFW dependencies.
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
        DRAGGING_CONTROL
    }

    private State state = State.IDLE;
    private int startX;
    private int startY;
    private int lastX;
    private int lastY;
    private long pressTimeMs;
    private boolean canScrollDrag;
    private int scrollX;
    private int scrollY;

    public void reset()
    {
        this.state = State.IDLE;
        this.canScrollDrag = false;
        this.scrollX = 0;
        this.scrollY = 0;
    }

    public void press(int x, int y, long nowMs, boolean canScrollDrag)
    {
        this.state = State.HOLDING;
        this.startX = x;
        this.startY = y;
        this.lastX = x;
        this.lastY = y;
        this.pressTimeMs = nowMs;
        this.canScrollDrag = canScrollDrag;
        this.scrollX = 0;
        this.scrollY = 0;
    }

    public boolean release()
    {
        boolean wasLongPressed = this.state == State.LONG_PRESSED;

        this.reset();

        return wasLongPressed;
    }

    /**
     * Advances the gesture state for the current pointer position and timestamp.
     *
     * @return {@code true} on the exact frame a long-press completes.
     */
    public boolean update(int x, int y, long nowMs)
    {
        if (this.state == State.IDLE || this.state == State.LONG_PRESSED || this.state == State.DRAGGING_CONTROL)
        {
            return false;
        }

        int dxFromStart = x - this.startX;
        int dyFromStart = y - this.startY;
        boolean movedPastDeadzone = (dxFromStart * dxFromStart + dyFromStart * dyFromStart) > (DEADZONE_PX * DEADZONE_PX);

        if (this.state == State.HOLDING)
        {
            if (movedPastDeadzone)
            {
                this.state = this.canScrollDrag && nowMs - this.pressTimeMs < SCROLL_WINDOW_MS ? State.SCROLLING : State.DRAGGING_CONTROL;
                this.lastX = x;
                this.lastY = y;

                return false;
            }

            if (nowMs - this.pressTimeMs >= LONG_PRESS_MS)
            {
                this.state = State.LONG_PRESSED;

                return true;
            }

            return false;
        }

        if (this.state == State.SCROLLING)
        {
            int stepX = x - this.lastX;
            int stepY = y - this.lastY;

            this.lastX = x;
            this.lastY = y;
            this.scrollX += stepX;
            this.scrollY += stepY;
        }

        return false;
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
     * Progress in {@code [0, 1]} for rendering the long-press indicator ring.
     * Returns {@code 0} before {@link #INDICATOR_DELAY_MS} or outside {@link State#HOLDING}.
     */
    public float getLongPressProgress(long nowMs)
    {
        if (this.state != State.HOLDING)
        {
            return 0F;
        }

        long elapsed = nowMs - this.pressTimeMs;

        if (elapsed < INDICATOR_DELAY_MS)
        {
            return 0F;
        }

        float span = Math.max(1F, (float) (LONG_PRESS_MS - INDICATOR_DELAY_MS));

        return Math.min(1F, (elapsed - INDICATOR_DELAY_MS) / span);
    }

    public State getState()
    {
        return this.state;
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

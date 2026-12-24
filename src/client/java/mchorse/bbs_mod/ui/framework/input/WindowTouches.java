package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.TouchEvent;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * What the fingers did on a window and its menu hasn't read yet.
 */
final class WindowTouches
{
    /** With no reading for this long, there is no menu to give the touches to. */
    private static final long READING_MS = 500L;

    private final Queue<Touch> queue = new ArrayDeque<>();
    private final TouchInput input;
    private long lastRead;

    /** A {@link TouchEvent} with the position from 0 to 1, as SDL gives it. */
    private record Touch(int id, TouchEvent.Phase phase, float x, float y)
    {}

    private static int scale(float position, int size)
    {
        return Math.max(0, Math.min(size - 1, (int) (position * size)));
    }

    WindowTouches(TouchInput input)
    {
        this.input = input;
    }

    void add(int id, TouchEvent.Phase phase, float x, float y)
    {
        this.queue.add(new Touch(id, phase, x, y));
    }

    boolean isRead()
    {
        return System.currentTimeMillis() - this.lastRead <= READING_MS;
    }

    /**
     * @param width of the menu that fills the window, same for {@code height}
     * @return the next thing a finger did, or {@code null}; asking keeps the touches coming here
     */
    TouchEvent poll(int width, int height)
    {
        this.lastRead = System.currentTimeMillis();

        Touch touch = this.queue.poll();

        return touch == null ? null : new TouchEvent(touch.id, touch.phase, scale(touch.x, width), scale(touch.y, height));
    }

    /** Leaves the next touches to the game. */
    void pause()
    {
        this.lastRead = 0L;
        this.queue.clear();
        this.input.forget(this);
    }
}

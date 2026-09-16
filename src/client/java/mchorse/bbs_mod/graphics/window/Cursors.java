package mchorse.bbs_mod.graphics.window;

import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;
import java.util.Map;

/**
 * OS mouse cursors.
 *
 * <p>Elements ask for a cursor while rendering, through
 * {@link mchorse.bbs_mod.ui.framework.UIContext#setCursor}, and the active
 * {@link mchorse.bbs_mod.ui.framework.UIBaseMenu} applies whatever was asked for
 * at the end of the frame. Applied-cursor state lives on that menu — not here —
 * so closing a screen can reset without a process-wide static “current”.</p>
 */
public final class Cursors
{
    /**
     * The diagonal and "resize" shapes only arrived in GLFW 3.4, so every entry names a
     * fallback to try when the running natives return nothing for the first choice.
     */
    public enum Cursor
    {
        ARROW(GLFW.GLFW_ARROW_CURSOR, GLFW.GLFW_ARROW_CURSOR),
        TEXT(GLFW.GLFW_IBEAM_CURSOR, GLFW.GLFW_ARROW_CURSOR),
        HAND(GLFW.GLFW_POINTING_HAND_CURSOR, GLFW.GLFW_HAND_CURSOR),
        RESIZE_EW(GLFW.GLFW_RESIZE_EW_CURSOR, GLFW.GLFW_HRESIZE_CURSOR),
        RESIZE_NS(GLFW.GLFW_RESIZE_NS_CURSOR, GLFW.GLFW_VRESIZE_CURSOR),
        RESIZE_NWSE(GLFW.GLFW_RESIZE_NWSE_CURSOR, GLFW.GLFW_RESIZE_ALL_CURSOR),
        RESIZE_NESW(GLFW.GLFW_RESIZE_NESW_CURSOR, GLFW.GLFW_RESIZE_ALL_CURSOR);

        public final int shape;
        public final int fallback;

        private Cursor(int shape, int fallback)
        {
            this.shape = shape;
            this.fallback = fallback;
        }
    }

    /** Process-wide GLFW standard-cursor handles; immutable after first create per shape. */
    private static final Map<Cursor, Long> HANDLES = new EnumMap<>(Cursor.class);

    private Cursors()
    {}

    /**
     * Apply {@code cursor} to the GLFW window when it differs from {@code applied}.
     *
     * @return the cursor that is now applied (unchanged when the shape is unavailable)
     */
    public static Cursor apply(Cursor cursor, Cursor applied)
    {
        if (cursor == null)
        {
            cursor = Cursor.ARROW;
        }

        if (applied == null)
        {
            applied = Cursor.ARROW;
        }

        if (cursor == applied)
        {
            return applied;
        }

        long handle = handle(cursor);

        if (handle == 0L && cursor != Cursor.ARROW)
        {
            /* Nothing usable for this shape, leave whatever is up rather than flickering */
            return applied;
        }

        GLFW.glfwSetCursor(Window.getWindow(), handle);

        return cursor;
    }

    private static long handle(Cursor cursor)
    {
        Long cached = HANDLES.get(cursor);

        if (cached != null)
        {
            return cached;
        }

        long handle = GLFW.glfwCreateStandardCursor(cursor.shape);

        if (handle == 0L && cursor.fallback != cursor.shape)
        {
            handle = GLFW.glfwCreateStandardCursor(cursor.fallback);
        }

        HANDLES.put(cursor, handle);

        return handle;
    }
}

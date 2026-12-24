package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.settings.values.ui.DetachedWindowPlacement;

import com.mojang.renderpearl.api.device.GpuSurface;

import java.util.List;

/**
 * Per-window native ownership. Callbacks use stable BBS input codes on every backend.
 */
public interface NativeWindowSurface extends AutoCloseable
{
    int RELEASE = 0;
    int PRESS = 1;
    int REPEAT = 2;
    int KEY_ESCAPE = 256;

    interface Scope extends AutoCloseable
    {
        @Override
        void close();
    }

    interface Listener
    {
        void closeRequested();

        void focusChanged(boolean focused);

        void mouseButton(int button, int action);

        void scroll(double horizontal, double vertical);

        void key(int key, int scan, int action, int modifiers);

        void text(int codepoint);

        /**
         * Text that is still being composed, empty when there is no longer any.
         *
         * @param start code point the caret is at
         * @param length code points from there that are being changed
         */
        void composing(String text, int start, int length);

        void filesDropped(List<String> paths);
    }

    long handle();

    default GpuSurface gpuSurface()
    {
        return null;
    }

    /** The caller must exclusively own this context until the scope closes, including across thread transfers. */
    Scope activate();

    void swap();

    void listen(Listener listener);

    int width();

    int height();

    int pixelWidth();

    int pixelHeight();

    double cursorX();

    double cursorY();

    boolean focused();

    boolean hovered();

    boolean minimized();

    boolean shouldClose();

    boolean maximized();

    /** Position and size of the content on the desktop. */
    DetachedWindowPlacement.Bounds bounds();

    /** Work areas of the connected monitors, the primary one first. */
    List<DetachedWindowPlacement.Bounds> monitors();

    /** Puts a window that isn't shown yet in its place. */
    void place(DetachedWindowPlacement placement);

    /** @param typing whether there is something to type in, as text isn't delivered otherwise */
    void setTextInput(boolean typing);

    /** Tells the system where the text is typed, in the units of {@link #width()} and {@link #height()}. */
    void setTextInputArea(int x, int y, int w, int h);

    /** @param focus whether the window takes the keyboard when it appears */
    void show(boolean focus);

    /**
     * Native event payloads are consumed synchronously, never retained across polling.
     */
    default void dispatch(Object event)
    {}

    @Override
    void close();
}

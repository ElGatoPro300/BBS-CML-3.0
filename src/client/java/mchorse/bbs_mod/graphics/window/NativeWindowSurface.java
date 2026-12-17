package mchorse.bbs_mod.graphics.window;

import com.mojang.renderpearl.api.device.GpuSurface;

import org.lwjgl.opengl.GLCapabilities;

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
    }

    long handle();

    GLCapabilities capabilities();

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

    void show();

    /**
     * Native event payloads are consumed synchronously, never retained across polling.
     */
    default void dispatch(Object event)
    {}

    @Override
    void close();
}

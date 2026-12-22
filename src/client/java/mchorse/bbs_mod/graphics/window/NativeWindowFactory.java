package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.settings.values.ui.DetachedWindowPlacement;

import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.Callbacks;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;

import java.util.ArrayList;
import java.util.List;

/**
 * GLFW allocation for secondary detached editor windows.
 */
public final class NativeWindowFactory
{
    private NativeWindowFactory()
    {}

    public static NativeWindowSurface create(String title)
    {
        return new Surface(title);
    }

    private static final class Surface implements NativeWindowSurface
    {
        private final long handle;
        private final GLCapabilities capabilities;

        private Surface(String title)
        {
            long main = GLFW.glfwGetCurrentContext();
            GLCapabilities previous = GL.getCapabilities();

            GLFW.glfwDefaultWindowHints();
            GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 3);
            GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 2);
            GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
            this.handle = GLFW.glfwCreateWindow(800, 500, title, 0L, main);
            GLFW.glfwDefaultWindowHints();

            if (this.handle == 0L)
            {
                throw new IllegalStateException("GLFW window creation failed");
            }

            try
            {
                GLFW.glfwMakeContextCurrent(this.handle);
                this.capabilities = GL.createCapabilities();
                GLFW.glfwSwapInterval(0);
                NativeWindowIcon.apply(this.handle);
            }
            catch (RuntimeException failure)
            {
                GLFW.glfwDestroyWindow(this.handle);
                throw failure;
            }
            finally
            {
                GLFW.glfwMakeContextCurrent(main);
                GL.setCapabilities(previous);
            }
        }

        @Override
        public long handle()
        {
            return this.handle;
        }

        @Override
        public GLCapabilities capabilities()
        {
            return this.capabilities;
        }

        @Override
        public Scope activate()
        {
            long previous = GLFW.glfwGetCurrentContext();
            GLCapabilities capabilities = previous == 0L ? null : GL.getCapabilities();

            GLFW.glfwMakeContextCurrent(this.handle);
            GL.setCapabilities(this.capabilities);

            return () ->
            {
                GLFW.glfwMakeContextCurrent(previous);
                GL.setCapabilities(capabilities);
            };
        }

        @Override
        public void swap()
        {
            GLFW.glfwSwapBuffers(this.handle);
        }

        @Override
        public void listen(Listener listener)
        {
            GLFW.glfwSetWindowCloseCallback(this.handle, handle -> listener.closeRequested());
            GLFW.glfwSetWindowFocusCallback(this.handle, (handle, focused) -> listener.focusChanged(focused));
            GLFW.glfwSetMouseButtonCallback(this.handle, (handle, button, action, mods) -> listener.mouseButton(button, action));
            GLFW.glfwSetScrollCallback(this.handle, (handle, horizontal, vertical) -> listener.scroll(horizontal, vertical));
            GLFW.glfwSetKeyCallback(this.handle, (handle, key, scan, action, mods) -> listener.key(key, scan, action, mods));
            GLFW.glfwSetCharCallback(this.handle, (handle, codepoint) -> listener.text(codepoint));
        }

        @Override
        public int width()
        {
            int[] width = new int[1];

            GLFW.glfwGetWindowSize(this.handle, width, new int[1]);

            return width[0];
        }

        @Override
        public int height()
        {
            int[] height = new int[1];

            GLFW.glfwGetWindowSize(this.handle, new int[1], height);

            return height[0];
        }

        @Override
        public int pixelWidth()
        {
            int[] width = new int[1];

            GLFW.glfwGetFramebufferSize(this.handle, width, new int[1]);

            return width[0];
        }

        @Override
        public int pixelHeight()
        {
            int[] height = new int[1];

            GLFW.glfwGetFramebufferSize(this.handle, new int[1], height);

            return height[0];
        }

        @Override
        public double cursorX()
        {
            double[] x = new double[1];

            GLFW.glfwGetCursorPos(this.handle, x, new double[1]);

            return x[0];
        }

        @Override
        public double cursorY()
        {
            double[] y = new double[1];

            GLFW.glfwGetCursorPos(this.handle, new double[1], y);

            return y[0];
        }

        @Override
        public boolean focused()
        {
            return GLFW.glfwGetWindowAttrib(this.handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
        }

        @Override
        public boolean hovered()
        {
            return GLFW.glfwGetWindowAttrib(this.handle, GLFW.GLFW_HOVERED) == GLFW.GLFW_TRUE;
        }

        @Override
        public boolean minimized()
        {
            return GLFW.glfwGetWindowAttrib(this.handle, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_TRUE;
        }

        @Override
        public boolean shouldClose()
        {
            return GLFW.glfwWindowShouldClose(this.handle);
        }

        @Override
        public boolean maximized()
        {
            return GLFW.glfwGetWindowAttrib(this.handle, GLFW.GLFW_MAXIMIZED) == GLFW.GLFW_TRUE;
        }

        @Override
        public DetachedWindowPlacement.Bounds bounds()
        {
            int[] x = new int[1];
            int[] y = new int[1];

            if (this.positionable())
            {
                GLFW.glfwGetWindowPos(this.handle, x, y);
            }

            return new DetachedWindowPlacement.Bounds(x[0], y[0], this.width(), this.height());
        }

        @Override
        public List<DetachedWindowPlacement.Bounds> monitors()
        {
            List<DetachedWindowPlacement.Bounds> monitors = new ArrayList<>();
            PointerBuffer handles = GLFW.glfwGetMonitors();

            for (int i = 0; handles != null && i < handles.limit(); i++)
            {
                int[] x = new int[1];
                int[] y = new int[1];
                int[] w = new int[1];
                int[] h = new int[1];

                GLFW.glfwGetMonitorWorkarea(handles.get(i), x, y, w, h);

                if (w[0] > 0 && h[0] > 0)
                {
                    monitors.add(new DetachedWindowPlacement.Bounds(x[0], y[0], w[0], h[0]));
                }
            }

            return monitors;
        }

        @Override
        public void place(DetachedWindowPlacement placement)
        {
            DetachedWindowPlacement.Bounds bounds = placement.bounds();

            if (this.positionable())
            {
                GLFW.glfwSetWindowPos(this.handle, bounds.x(), bounds.y());
            }

            GLFW.glfwSetWindowSize(this.handle, bounds.w(), bounds.h());

            if (placement.maximized())
            {
                GLFW.glfwMaximizeWindow(this.handle);
            }
        }

        /** Wayland doesn't tell a window where it is, nor lets it choose. */
        private boolean positionable()
        {
            return GLFW.glfwGetPlatform() != GLFW.GLFW_PLATFORM_WAYLAND;
        }

        @Override
        public void show(boolean focus)
        {
            GLFW.glfwSetWindowAttrib(this.handle, GLFW.GLFW_FOCUS_ON_SHOW, focus ? GLFW.GLFW_TRUE : GLFW.GLFW_FALSE);
            GLFW.glfwShowWindow(this.handle);
        }

        @Override
        public void close()
        {
            Callbacks.glfwFreeCallbacks(this.handle);
            GLFW.glfwDestroyWindow(this.handle);
        }
    }
}

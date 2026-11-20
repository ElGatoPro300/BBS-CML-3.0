package mchorse.bbs_mod.graphics.window;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.system.MemoryStack;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * SDL3 allocation for secondary detached editor windows on Minecraft 26.3+.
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
        private final long glContext;
        private final GLCapabilities capabilities;
        private boolean closed;

        private Surface(String title)
        {
            long mainWindow = SDLVideo.SDL_GL_GetCurrentWindow();
            long mainContext = SDLVideo.SDL_GL_GetCurrentContext();
            GLCapabilities previous = GL.getCapabilities();

            SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_SHARE_WITH_CURRENT_CONTEXT, 1);
            this.handle = SDLVideo.SDL_CreateWindow(title, 800, 500, SDLVideo.SDL_WINDOW_OPENGL | SDLVideo.SDL_WINDOW_RESIZABLE | SDLVideo.SDL_WINDOW_HIDDEN);

            if (this.handle == 0L)
            {
                throw new IllegalStateException("SDL3 window creation failed");
            }

            long ctx = 0L;

            try
            {
                ctx = SDLVideo.SDL_GL_CreateContext(this.handle);

                if (ctx == 0L)
                {
                    throw new IllegalStateException("SDL3 GL context creation failed");
                }

                this.glContext = ctx;
                SDLVideo.SDL_GL_MakeCurrent(this.handle, this.glContext);
                this.capabilities = GL.createCapabilities();
                SDLVideo.SDL_GL_SetSwapInterval(0);
                NativeWindowIcon.apply(this.handle);
            }
            catch (RuntimeException failure)
            {
                if (ctx != 0L)
                {
                    SDLVideo.SDL_GL_DestroyContext(ctx);
                }

                SDLVideo.SDL_DestroyWindow(this.handle);
                throw failure;
            }
            finally
            {
                if (mainWindow != 0L && mainContext != 0L)
                {
                    SDLVideo.SDL_GL_MakeCurrent(mainWindow, mainContext);
                }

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
            long prevWindow = SDLVideo.SDL_GL_GetCurrentWindow();
            long prevContext = SDLVideo.SDL_GL_GetCurrentContext();
            GLCapabilities prevCaps = prevContext == 0L ? null : GL.getCapabilities();

            SDLVideo.SDL_GL_MakeCurrent(this.handle, this.glContext);
            GL.setCapabilities(this.capabilities);

            return () ->
            {
                if (prevWindow != 0L && prevContext != 0L)
                {
                    SDLVideo.SDL_GL_MakeCurrent(prevWindow, prevContext);
                }

                GL.setCapabilities(prevCaps);
            };
        }

        @Override
        public void swap()
        {
            SDLVideo.SDL_GL_SwapWindow(this.handle);
        }

        @Override
        public void listen(Listener listener)
        {}

        @Override
        public int width()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                SDLVideo.SDL_GetWindowSize(this.handle, w, h);

                return Math.max(1, w.get(0));
            }
        }

        @Override
        public int height()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                SDLVideo.SDL_GetWindowSize(this.handle, w, h);

                return Math.max(1, h.get(0));
            }
        }

        @Override
        public int pixelWidth()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                SDLVideo.SDL_GetWindowSizeInPixels(this.handle, w, h);

                return Math.max(1, w.get(0));
            }
        }

        @Override
        public int pixelHeight()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer w = stack.mallocInt(1);
                IntBuffer h = stack.mallocInt(1);
                SDLVideo.SDL_GetWindowSizeInPixels(this.handle, w, h);

                return Math.max(1, h.get(0));
            }
        }

        @Override
        public double cursorX()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                FloatBuffer x = stack.mallocFloat(1);
                FloatBuffer y = stack.mallocFloat(1);
                SDLMouse.SDL_GetMouseState(x, y);

                return x.get(0);
            }
        }

        @Override
        public double cursorY()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                FloatBuffer x = stack.mallocFloat(1);
                FloatBuffer y = stack.mallocFloat(1);
                SDLMouse.SDL_GetMouseState(x, y);

                return y.get(0);
            }
        }

        @Override
        public boolean focused()
        {
            return (SDLVideo.SDL_GetWindowFlags(this.handle) & SDLVideo.SDL_WINDOW_INPUT_FOCUS) != 0L;
        }

        @Override
        public boolean hovered()
        {
            return (SDLVideo.SDL_GetWindowFlags(this.handle) & SDLVideo.SDL_WINDOW_MOUSE_FOCUS) != 0L;
        }

        @Override
        public boolean minimized()
        {
            return (SDLVideo.SDL_GetWindowFlags(this.handle) & SDLVideo.SDL_WINDOW_MINIMIZED) != 0L;
        }

        @Override
        public boolean shouldClose()
        {
            return this.closed;
        }

        @Override
        public void show()
        {
            SDLVideo.SDL_ShowWindow(this.handle);
        }

        @Override
        public void close()
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;
            SDLVideo.SDL_GL_DestroyContext(this.glContext);
            SDLVideo.SDL_DestroyWindow(this.handle);
        }
    }
}

package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuSurface;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.lwjgl.sdl.SDL_MouseButtonEvent;
import org.lwjgl.sdl.SDL_MouseWheelEvent;
import org.lwjgl.system.MemoryStack;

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
        return GlState.isOpenGl() ? new GlSurface(title) : new VulkanSurface(title);
    }

    private abstract static class SdlSurface implements NativeWindowSurface
    {
        protected final long handle;
        private Listener listener;
        private double cursorX;
        private double cursorY;
        protected boolean closed;

        protected SdlSurface(long handle)
        {
            if (handle == 0L)
            {
                throw new IllegalStateException("SDL3 window creation failed");
            }

            this.handle = handle;
        }

        @Override
        public long handle()
        {
            return this.handle;
        }

        @Override
        public void listen(Listener listener)
        {
            this.listener = listener;
        }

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
            return this.cursorX;
        }

        @Override
        public double cursorY()
        {
            return this.cursorY;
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
        public void dispatch(Object payload)
        {
            if (this.closed || !(payload instanceof SDL_Event event))
            {
                return;
            }

            Listener target = this.listener;
            int type = event.type();

            if (type == SDLEvents.SDL_EVENT_MOUSE_MOTION)
            {
                this.cursorX = event.motion().x();
                this.cursorY = event.motion().y();
                return;
            }

            if (target == null)
            {
                return;
            }

            if (type == SDLEvents.SDL_EVENT_WINDOW_CLOSE_REQUESTED)
            {
                target.closeRequested();
            }
            else if (type == SDLEvents.SDL_EVENT_WINDOW_FOCUS_GAINED)
            {
                SDLKeyboard.SDL_StartTextInput(this.handle);
                target.focusChanged(true);
            }
            else if (type == SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST)
            {
                SDLKeyboard.SDL_StopTextInput(this.handle);
                target.focusChanged(false);
            }
            else if (type == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN || type == SDLEvents.SDL_EVENT_MOUSE_BUTTON_UP)
            {
                SDL_MouseButtonEvent button = event.button();
                this.cursorX = button.x();
                this.cursorY = button.y();
                int action = type == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN ? PRESS : RELEASE;
                target.mouseButton(SdlInput.toButton(button.button() & 0xFF), action);
            }
            else if (type == SDLEvents.SDL_EVENT_MOUSE_WHEEL)
            {
                SDL_MouseWheelEvent wheel = event.wheel();
                double flip = wheel.direction() == SDLMouse.SDL_MOUSEWHEEL_FLIPPED ? -1D : 1D;
                target.scroll(wheel.x() * flip, wheel.y() * flip);
            }
            else if (type == SDLEvents.SDL_EVENT_KEY_DOWN || type == SDLEvents.SDL_EVENT_KEY_UP)
            {
                SDL_KeyboardEvent key = event.key();
                int action = type == SDLEvents.SDL_EVENT_KEY_UP ? RELEASE : (key.repeat() ? REPEAT : PRESS);
                target.key(SdlInput.toKey(key.scancode()), key.scancode(), action, SdlInput.toModifiers(key.mod() & 0xFFFF));
            }
            else if (type == SDLEvents.SDL_EVENT_TEXT_INPUT)
            {
                String text = event.text().textString();

                if (text != null)
                {
                    text.codePoints().forEach(target::text);
                }
            }
        }
    }

    private static final class VulkanSurface extends SdlSurface
    {
        private final GpuSurface gpuSurface;

        private VulkanSurface(String title)
        {
            super(SDLVideo.SDL_CreateWindow(title, 800, 500,
                SDLVideo.SDL_WINDOW_VULKAN | SDLVideo.SDL_WINDOW_RESIZABLE | SDLVideo.SDL_WINDOW_HIDDEN));

            try
            {
                NativeWindowIcon.apply(this.handle);
                this.gpuSurface = RenderSystem.getDevice().createSurface(this.handle, () -> this.closed, false);
            }
            catch (RuntimeException failure)
            {
                SDLVideo.SDL_DestroyWindow(this.handle);
                throw failure;
            }
        }

        @Override
        public GLCapabilities capabilities()
        {
            return null;
        }

        @Override
        public GpuSurface gpuSurface()
        {
            return this.gpuSurface;
        }

        @Override
        public Scope activate()
        {
            return () -> {};
        }

        @Override
        public void swap()
        {}

        @Override
        public void close()
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;

            try
            {
                if (this.gpuSurface != null && !this.gpuSurface.isAcquired())
                {
                    this.gpuSurface.close();
                }
            }
            catch (RuntimeException ignored)
            {}

            SDLKeyboard.SDL_StopTextInput(this.handle);
            SDLVideo.SDL_DestroyWindow(this.handle);
        }
    }

    private static final class GlSurface extends SdlSurface
    {
        private final long glContext;
        private final GLCapabilities capabilities;

        private GlSurface(String title)
        {
            super(createGlWindow(title));

            long mainWindow = SDLVideo.SDL_GL_GetCurrentWindow();
            long mainContext = SDLVideo.SDL_GL_GetCurrentContext();
            GLCapabilities previous = GL.getCapabilities();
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

        private static long createGlWindow(String title)
        {
            SDLVideo.SDL_GL_SetAttribute(SDLVideo.SDL_GL_SHARE_WITH_CURRENT_CONTEXT, 1);

            return SDLVideo.SDL_CreateWindow(title, 800, 500,
                SDLVideo.SDL_WINDOW_OPENGL | SDLVideo.SDL_WINDOW_RESIZABLE | SDLVideo.SDL_WINDOW_HIDDEN);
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
                else
                {
                    SDLVideo.SDL_GL_MakeCurrent(0L, 0L);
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
        public void close()
        {
            if (this.closed)
            {
                return;
            }

            this.closed = true;
            long mainWindow = SDLVideo.SDL_GL_GetCurrentWindow();
            long mainContext = SDLVideo.SDL_GL_GetCurrentContext();
            GLCapabilities prevCaps = mainContext == 0L ? null : GL.getCapabilities();

            SDLKeyboard.SDL_StopTextInput(this.handle);
            SDLVideo.SDL_GL_DestroyContext(this.glContext);
            SDLVideo.SDL_DestroyWindow(this.handle);

            if (mainWindow != 0L && mainContext != 0L && mainWindow != this.handle)
            {
                SDLVideo.SDL_GL_MakeCurrent(mainWindow, mainContext);
                GL.setCapabilities(prevCaps);
            }
        }
    }
}

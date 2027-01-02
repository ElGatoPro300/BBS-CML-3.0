package mchorse.bbs_mod.graphics.window;

import mchorse.bbs_mod.settings.values.ui.DetachedWindowPlacement;
import mchorse.bbs_mod.ui.utils.keys.SdlInput;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuSurface;

import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLKeyboard;
import org.lwjgl.sdl.SDLMouse;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_DropEvent;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_KeyboardEvent;
import org.lwjgl.sdl.SDL_MouseButtonEvent;
import org.lwjgl.sdl.SDL_MouseWheelEvent;
import org.lwjgl.sdl.SDL_Rect;
import org.lwjgl.sdl.SDL_TextEditingEvent;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * SDL3 allocation for secondary detached editor windows on Minecraft 26.3+.
 */
public final class NativeWindowFactory
{
    private NativeWindowFactory()
    {}

    public static NativeWindowSurface create(String title)
    {
        return new VulkanSurface(title);
    }

    private abstract static class SdlSurface implements NativeWindowSurface
    {
        protected final long handle;
        private Listener listener;
        private double cursorX;
        private double cursorY;
        protected boolean closed;
        private boolean typing;
        /** Where the text is typed: x, y, width and height. */
        private int[] textArea = new int[4];
        private final List<String> dropped = new ArrayList<>();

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
        public boolean maximized()
        {
            return (SDLVideo.SDL_GetWindowFlags(this.handle) & SDLVideo.SDL_WINDOW_MAXIMIZED) != 0L;
        }

        @Override
        public DetachedWindowPlacement.Bounds bounds()
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                IntBuffer x = stack.callocInt(1);
                IntBuffer y = stack.callocInt(1);

                if (this.positionable())
                {
                    SDLVideo.SDL_GetWindowPosition(this.handle, x, y);
                }

                return new DetachedWindowPlacement.Bounds(x.get(0), y.get(0), this.width(), this.height());
            }
        }

        @Override
        public List<DetachedWindowPlacement.Bounds> monitors()
        {
            List<DetachedWindowPlacement.Bounds> monitors = new ArrayList<>();
            int primary = SDLVideo.SDL_GetPrimaryDisplay();
            IntBuffer displays = SDLVideo.SDL_GetDisplays();

            this.addMonitor(monitors, primary);

            if (displays == null)
            {
                return monitors;
            }

            try
            {
                for (int i = displays.position(); i < displays.limit(); i++)
                {
                    if (displays.get(i) != primary)
                    {
                        this.addMonitor(monitors, displays.get(i));
                    }
                }
            }
            finally
            {
                SDLStdinc.SDL_free(displays);
            }

            return monitors;
        }

        private void addMonitor(List<DetachedWindowPlacement.Bounds> monitors, int display)
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                SDL_Rect area = SDL_Rect.calloc(stack);

                if (display != 0 && SDLVideo.SDL_GetDisplayUsableBounds(display, area) && area.w() > 0 && area.h() > 0)
                {
                    monitors.add(new DetachedWindowPlacement.Bounds(area.x(), area.y(), area.w(), area.h()));
                }
            }
        }

        @Override
        public void place(DetachedWindowPlacement placement)
        {
            DetachedWindowPlacement.Bounds bounds = placement.bounds();

            if (this.positionable())
            {
                SDLVideo.SDL_SetWindowPosition(this.handle, bounds.x(), bounds.y());
            }

            SDLVideo.SDL_SetWindowSize(this.handle, bounds.w(), bounds.h());

            if (placement.maximized())
            {
                /* SDL keeps this for a hidden window and applies it when it is shown */
                SDLVideo.SDL_MaximizeWindow(this.handle);
            }
        }

        /** Wayland doesn't tell a window where it is, nor lets it choose. */
        private boolean positionable()
        {
            return !"wayland".equals(SDLVideo.SDL_GetCurrentVideoDriver());
        }

        @Override
        public void show(boolean focus)
        {
            if (focus)
            {
                SDLVideo.SDL_ShowWindow(this.handle);

                return;
            }

            SDLHints.SDL_SetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN, "0");

            try
            {
                SDLVideo.SDL_ShowWindow(this.handle);
            }
            finally
            {
                SDLHints.SDL_ResetHint(SDLHints.SDL_HINT_WINDOW_ACTIVATE_WHEN_SHOWN);
            }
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
                this.updateTextInput(true);
                target.focusChanged(true);
            }
            else if (type == SDLEvents.SDL_EVENT_WINDOW_FOCUS_LOST)
            {
                this.updateTextInput(false);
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
            else if (type == SDLEvents.SDL_EVENT_TEXT_EDITING)
            {
                SDL_TextEditingEvent edit = event.edit();
                String text = edit.textString();

                target.composing(text == null ? "" : text, edit.start(), edit.length());
            }
            else if (type >= SDLEvents.SDL_EVENT_DROP_FILE && type <= SDLEvents.SDL_EVENT_DROP_POSITION)
            {
                this.drop(target, type, event.drop());
            }
        }

        /** Several files come one by one, between a begin and a complete. */
        private void drop(Listener target, int type, SDL_DropEvent event)
        {
            if (type == SDLEvents.SDL_EVENT_DROP_BEGIN)
            {
                this.dropped.clear();
            }
            else if (type == SDLEvents.SDL_EVENT_DROP_FILE)
            {
                String path = event.dataString();

                if (path != null)
                {
                    this.dropped.add(path);
                }
            }
            else if (type == SDLEvents.SDL_EVENT_DROP_COMPLETE && !this.dropped.isEmpty())
            {
                target.filesDropped(List.copyOf(this.dropped));
                this.dropped.clear();
            }
        }

        @Override
        public void setTextInput(boolean typing)
        {
            this.typing = typing;
            this.updateTextInput(this.focused());
        }

        private void updateTextInput(boolean focused)
        {
            if (this.closed)
            {
                return;
            }

            if (this.typing && focused)
            {
                SDLKeyboard.SDL_StartTextInput(this.handle);
            }
            else
            {
                SDLKeyboard.SDL_StopTextInput(this.handle);
            }
        }

        @Override
        public void setTextInputArea(int x, int y, int w, int h)
        {
            int[] area = {x, y, w, h};

            if (this.closed || Arrays.equals(area, this.textArea))
            {
                return;
            }

            this.textArea = area;

            try (MemoryStack stack = MemoryStack.stackPush())
            {
                SDL_Rect.Buffer rect = SDL_Rect.malloc(1, stack);

                rect.get(0).set(x, y, w, h);
                SDLKeyboard.SDL_SetTextInputArea(this.handle, rect, 0);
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
}

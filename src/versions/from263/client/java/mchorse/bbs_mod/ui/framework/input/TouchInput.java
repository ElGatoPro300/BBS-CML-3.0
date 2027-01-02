package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.TouchEvent;

import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLHints;
import org.lwjgl.sdl.SDLPen;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDLTouch;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_TouchFingerEvent;
import org.lwjgl.system.Platform;

import java.nio.LongBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Touches of every window of BBS, taken from the events of SDL.
 *
 * <p>SDL also makes a mouse out of the first finger, which is what the rest of the game works with.
 * That is turned off while a menu of BBS reads the touches, or it would get everything twice.</p>
 */
public final class TouchInput
{
    /** By the SDL handle of the window. */
    private final Map<Long, WindowTouches> windows = new HashMap<>();
    /** Fingers that came down on a menu of BBS. */
    private final Map<Finger, Contact> contacts = new HashMap<>();
    /** Fingers that came down with nobody reading, which are the mouse of the game until they are lifted. */
    private final Set<Finger> others = new HashSet<>();

    private int lastId;
    private boolean available = Platform.get() == Platform.WINDOWS;
    private boolean mouseOff;

    private record Finger(long device, long id)
    {}

    private record Contact(WindowTouches window, int id)
    {}

    /** @return whether it is a screen; touchpads and the pen, which SDL also gives as touches, are already the mouse */
    private static boolean isScreen(long device)
    {
        return device != SDLPen.SDL_PEN_TOUCHID && device != SDLTouch.SDL_TOUCH_MOUSEID && SDLTouch.SDL_GetTouchDeviceType(device) == SDLTouch.SDL_TOUCH_DEVICE_DIRECT;
    }

    /** @return the touches of a window, or {@code null} when there is only the mouse */
    WindowTouches get(long window)
    {
        return this.isAvailable() ? this.windows.computeIfAbsent(window, (handle) -> new WindowTouches(this)) : null;
    }

    /**
     * Windows only tells about the touch screen with the first touch, so there it is taken for
     * granted. The mouse works as such with it or without it.
     */
    private boolean isAvailable()
    {
        if (this.available)
        {
            return true;
        }

        LongBuffer devices = SDLTouch.SDL_GetTouchDevices();

        if (devices == null)
        {
            return false;
        }

        try
        {
            for (int i = devices.position(); i < devices.limit(); i++)
            {
                this.available |= isScreen(devices.get(i));
            }
        }
        finally
        {
            SDLStdinc.SDL_free(devices);
        }

        return this.available;
    }

    /** Has to be called before the events of a frame are read. */
    public void update()
    {
        boolean read = false;

        for (WindowTouches window : this.windows.values())
        {
            read |= window.isRead();
        }

        /* A finger that is the mouse has to be lifted as such, or its button would stay down */
        if (read == this.mouseOff || (read && !this.others.isEmpty()))
        {
            return;
        }

        this.mouseOff = read;

        if (read)
        {
            SDLHints.SDL_SetHintWithPriority(SDLHints.SDL_HINT_TOUCH_MOUSE_EVENTS, "0", SDLHints.SDL_HINT_OVERRIDE);
        }
        else
        {
            SDLHints.SDL_ResetHint(SDLHints.SDL_HINT_TOUCH_MOUSE_EVENTS);
            this.windows.values().removeIf((window) -> !window.isRead());
        }
    }

    /** @return whether the event was of a finger on a menu of BBS, and so isn't for anyone else */
    public boolean take(SDL_Event event)
    {
        int type = event.type();

        if (type < SDLEvents.SDL_EVENT_FINGER_DOWN || type > SDLEvents.SDL_EVENT_FINGER_CANCELED)
        {
            return false;
        }

        SDL_TouchFingerEvent touch = event.tfinger();
        Finger finger = new Finger(touch.touchID(), touch.fingerID());

        if (type == SDLEvents.SDL_EVENT_FINGER_DOWN)
        {
            this.press(finger, this.windows.get(SDLEvents.SDL_GetWindowFromEvent(event)));
        }

        Contact contact = this.contacts.get(finger);

        if (contact != null)
        {
            contact.window.add(contact.id, this.getPhase(type), touch.x(), touch.y());
        }

        if (type == SDLEvents.SDL_EVENT_FINGER_UP || type == SDLEvents.SDL_EVENT_FINGER_CANCELED)
        {
            this.contacts.remove(finger);
            this.others.remove(finger);
        }

        return contact != null;
    }

    private void press(Finger finger, WindowTouches window)
    {
        if (!isScreen(finger.device))
        {
            return;
        }

        if (window != null && window.isRead())
        {
            this.lastId = (this.lastId + 1) & Integer.MAX_VALUE;
            this.contacts.put(finger, new Contact(window, this.lastId));
        }
        else
        {
            this.others.add(finger);
        }
    }

    private TouchEvent.Phase getPhase(int type)
    {
        return switch (type)
        {
            case SDLEvents.SDL_EVENT_FINGER_DOWN -> TouchEvent.Phase.DOWN;
            case SDLEvents.SDL_EVENT_FINGER_MOTION -> TouchEvent.Phase.MOVE;
            case SDLEvents.SDL_EVENT_FINGER_UP -> TouchEvent.Phase.UP;
            default -> TouchEvent.Phase.CANCEL;
        };
    }

    /** Lets go of every finger, for when the game throws away events and theirs could be among them. */
    public void cancel()
    {
        for (Contact contact : this.contacts.values())
        {
            contact.window.add(contact.id, TouchEvent.Phase.CANCEL, 0F, 0F);
        }

        this.contacts.clear();
        this.others.clear();
    }

    void forget(WindowTouches window)
    {
        this.contacts.values().removeIf((contact) -> contact.window == window);
    }
}

package mchorse.bbs_mod.ui.framework.input;

import org.lwjgl.sdl.SDLEvents;
import org.lwjgl.sdl.SDLPen;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_PenAxisEvent;

/**
 * What a drawing pen tells besides being the mouse, which SDL already makes out of it: how hard it is
 * pressed and whether it is turned around to its eraser.
 */
public final class PenInput
{
    /** The last one told. A pen that never tells it draws as if pressed all the way. */
    private float pressure = 1F;
    /** Pressure while it touches: what it tells once lifted isn't part of what it drew. */
    private float strokePressure = 1F;
    private boolean seen;
    private boolean down;
    private boolean eraser;
    /** Whether the last click was of the pen and not of a mouse. */
    private boolean clicked;

    /** @return whether a pen was ever used since the game was opened */
    public boolean isSeen()
    {
        return this.seen;
    }

    /** @return whether what is being drawn is drawn with the pen */
    public boolean isDrawing()
    {
        return this.clicked;
    }

    public boolean isErasing()
    {
        return this.clicked && this.eraser;
    }

    /** @return from 0 to 1, always 1 with a mouse */
    public float getPressure()
    {
        return this.clicked ? this.strokePressure : 1F;
    }

    /** Looks at an event, which still is for everyone else. */
    public void follow(SDL_Event event)
    {
        int type = event.type();

        if (type == SDLEvents.SDL_EVENT_MOUSE_BUTTON_DOWN)
        {
            this.clicked = event.button().which() == SDLPen.SDL_PEN_MOUSEID;
        }
        else if (type == SDLEvents.SDL_EVENT_PEN_PROXIMITY_IN)
        {
            this.seen = true;
            this.pressure = 1F;
        }
        else if (type == SDLEvents.SDL_EVENT_PEN_DOWN || type == SDLEvents.SDL_EVENT_PEN_UP)
        {
            this.touch(type == SDLEvents.SDL_EVENT_PEN_DOWN, event.ptouch().eraser());
        }
        else if (type == SDLEvents.SDL_EVENT_PEN_AXIS)
        {
            SDL_PenAxisEvent axis = event.paxis();

            if (axis.axis() == SDLPen.SDL_PEN_AXIS_PRESSURE)
            {
                this.press(axis.value());
            }
        }
    }

    private void touch(boolean down, boolean eraser)
    {
        this.seen = true;
        this.down = down;

        if (down)
        {
            this.eraser = eraser;
            this.strokePressure = this.pressure;
        }
    }

    private void press(float value)
    {
        this.pressure = Math.max(0F, Math.min(1F, value));

        if (this.down)
        {
            this.strokePressure = this.pressure;
        }
    }
}

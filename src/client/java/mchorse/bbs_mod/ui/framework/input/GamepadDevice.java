package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.GamepadStyle;

import com.mojang.logging.LogUtils;

import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLGUID;
import org.lwjgl.sdl.SDLGamepad;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDL_GUID;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads the connected gamepad through SDL into a {@link GamepadSnapshot}.
 *
 * <p>The game doesn't use the gamepads of SDL, so they are turned on here the first time one is asked for. Their state
 * comes with the events that the game polls every frame.</p>
 */
public final class GamepadDevice
{
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final float AXIS_MAX = 32767F;
    private static final int GUID_SIZE = 33;

    private final GamepadSnapshot snapshot = new GamepadSnapshot();
    private GamepadStyle detectedStyle = GamepadStyle.XBOX;
    /** Instance of SDL of the gamepad in use, or 0. */
    private int id;
    /** Handle of the gamepad in use while it is open, or 0. */
    private long handle;
    private boolean started;
    private boolean available;

    public GamepadSnapshot getSnapshot()
    {
        return this.snapshot;
    }

    /** @return whether there is a gamepad and it could be read; otherwise the snapshot is empty */
    public boolean refresh()
    {
        this.use(this.find());

        if (this.handle != 0L)
        {
            this.read();

            return true;
        }

        this.snapshot.clear();

        return false;
    }

    /** @return the name of every connected gamepad by its GUID; two of the same model share it */
    public Map<String, String> getConnected()
    {
        Map<String, String> gamepads = new LinkedHashMap<>();

        for (int id : this.getIds())
        {
            String name = SDLGamepad.SDL_GetGamepadNameForID(id);

            gamepads.putIfAbsent(getGuid(id), name == null ? "" : name);
        }

        return gamepads;
    }

    /** @return what is written on the buttons, never {@link GamepadStyle#AUTO} */
    public GamepadStyle getStyle()
    {
        GamepadStyle style = GamepadSettings.getStyle();

        return style == GamepadStyle.AUTO ? this.detectedStyle : style;
    }

    /**
     * Makes the gamepad in use vibrate, replacing the vibration it had.
     *
     * @param strength from 0 to 1, 0 to stop it
     */
    void rumble(float strength, long durationMs)
    {
        if (this.handle == 0L)
        {
            return;
        }

        int speed = Math.round(Math.max(0F, Math.min(1F, strength)) * 0xFFFF);

        /* The heavy motor is for shocks, a hint is felt better in the light one */
        SDLGamepad.SDL_RumbleGamepad(this.handle, (short) (speed / 2), (short) speed, (int) durationMs);
    }

    private static String getGuid(int id)
    {
        try (MemoryStack stack = MemoryStack.stackPush())
        {
            SDL_GUID guid = SDL_GUID.malloc(stack);
            ByteBuffer text = stack.calloc(GUID_SIZE);

            SDLGamepad.SDL_GetGamepadGUIDForID(id, guid);
            SDLGUID.SDL_GUIDToString(guid, text);

            return MemoryUtil.memASCII(MemoryUtil.memAddress(text));
        }
    }

    /** Turns the gamepads of SDL on. It is tried once: what fails here fails every frame. */
    private boolean start()
    {
        if (!this.started)
        {
            this.started = true;
            this.available = SDLInit.SDL_InitSubSystem(SDLInit.SDL_INIT_GAMEPAD);

            if (!this.available)
            {
                LOGGER.warn("Couldn't turn the gamepads on: {}", SDLError.SDL_GetError());
            }
        }

        return this.available;
    }

    private int[] getIds()
    {
        IntBuffer buffer = this.start() ? SDLGamepad.SDL_GetGamepads() : null;

        if (buffer == null)
        {
            return new int[0];
        }

        try
        {
            int[] ids = new int[buffer.remaining()];

            buffer.get(buffer.position(), ids);

            return ids;
        }
        finally
        {
            SDLStdinc.SDL_free(buffer);
        }
    }

    private int find()
    {
        String preferred = GamepadSettings.getDevice();
        int[] ids = this.getIds();

        if (!preferred.isEmpty())
        {
            for (int id : ids)
            {
                if (preferred.equals(getGuid(id)))
                {
                    return id;
                }
            }
        }

        return ids.length == 0 ? 0 : ids[0];
    }

    private void use(int id)
    {
        if (this.id == id)
        {
            return;
        }

        if (this.handle != 0L)
        {
            SDLGamepad.SDL_CloseGamepad(this.handle);
        }

        this.id = id;
        this.handle = id == 0 ? 0L : SDLGamepad.SDL_OpenGamepad(id);
        this.detectedStyle = id == 0 ? GamepadStyle.XBOX : GamepadStyle.detect(SDLGamepad.SDL_GetGamepadNameForID(id), getGuid(id));

        if (id != 0 && this.handle == 0L)
        {
            LOGGER.warn("Couldn't open the gamepad: {}", SDLError.SDL_GetError());
        }
    }

    private void read()
    {
        this.snapshot.leftX = this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFTX);
        this.snapshot.leftY = this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFTY);
        this.snapshot.rightX = this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTX);
        this.snapshot.rightY = this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHTY);

        for (GamepadButton button : GamepadButton.values())
        {
            int id = this.getButtonId(button);

            if (id >= 0)
            {
                this.snapshot.setButton(button, SDLGamepad.SDL_GetGamepadButton(this.handle, id));
            }
        }

        this.snapshot.setTriggers(
            this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_LEFT_TRIGGER),
            this.getAxis(SDLGamepad.SDL_GAMEPAD_AXIS_RIGHT_TRIGGER),
            GamepadSettings.getTriggerThreshold()
        );
    }

    /** @return from -1 to 1 for a stick, from 0 to 1 for a trigger */
    private float getAxis(int axis)
    {
        return Math.max(-1F, SDLGamepad.SDL_GetGamepadAxis(this.handle, axis) / AXIS_MAX);
    }

    /** @return the SDL button, or -1 for the triggers, which are axes */
    private int getButtonId(GamepadButton button)
    {
        return switch (button)
        {
            case A -> SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH;
            case B -> SDLGamepad.SDL_GAMEPAD_BUTTON_EAST;
            case X -> SDLGamepad.SDL_GAMEPAD_BUTTON_WEST;
            case Y -> SDLGamepad.SDL_GAMEPAD_BUTTON_NORTH;
            case LB -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_SHOULDER;
            case RB -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_SHOULDER;
            case L3 -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_STICK;
            case R3 -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_STICK;
            case DPAD_UP -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_UP;
            case DPAD_DOWN -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_DOWN;
            case DPAD_LEFT -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_LEFT;
            case DPAD_RIGHT -> SDLGamepad.SDL_GAMEPAD_BUTTON_DPAD_RIGHT;
            case VIEW -> SDLGamepad.SDL_GAMEPAD_BUTTON_BACK;
            case MENU -> SDLGamepad.SDL_GAMEPAD_BUTTON_START;
            case LT, RT -> -1;
        };
    }
}

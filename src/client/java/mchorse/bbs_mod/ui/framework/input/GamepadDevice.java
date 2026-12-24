package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.GamepadStyle;

import com.mojang.logging.LogUtils;

import org.lwjgl.sdl.SDLError;
import org.lwjgl.sdl.SDLGUID;
import org.lwjgl.sdl.SDLGamepad;
import org.lwjgl.sdl.SDLInit;
import org.lwjgl.sdl.SDLPower;
import org.lwjgl.sdl.SDLSensor;
import org.lwjgl.sdl.SDLStdinc;
import org.lwjgl.sdl.SDL_GUID;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import org.slf4j.Logger;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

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
    static final int GYRO_AXES = 3;
    private static final String PORT_SEPARATOR = "@";

    private final GamepadSnapshot snapshot = new GamepadSnapshot();
    private final Set<GamepadButton> buttons = EnumSet.noneOf(GamepadButton.class);
    private GamepadStyle detectedStyle = GamepadStyle.XBOX;
    /** Connected gamepads and the preferred one when the one in use was picked, as it only changes with them. */
    private int[] foundIds = {};
    private String foundPreferred = "";
    private int found;
    /** Instance of SDL of the gamepad in use, or 0. */
    private int id;
    /** Handle of the gamepad in use while it is open, or 0. */
    private long handle;
    /** Color the light was set to, or -1 when it has its own. */
    private int light = -1;
    /** Whether the gyroscope was asked for in the gamepad in use. */
    private boolean gyro;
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

    /** @return whether the gamepad in use has the button */
    public boolean hasButton(GamepadButton button)
    {
        this.use(this.find());

        return this.buttons.contains(button);
    }

    /**
     * @return the name of every connected gamepad by what its setting saves: the GUID, which tells the model, followed
     * by the port when there are several of the same model
     */
    public Map<String, String> getConnected()
    {
        Map<String, String> gamepads = new LinkedHashMap<>();
        int[] ids = this.getIds();
        String[] keys = getKeys(ids);

        for (int i = 0; i < ids.length; i++)
        {
            String name = SDLGamepad.SDL_GetGamepadNameForID(ids[i]);

            gamepads.put(keys[i], name == null ? "" : name);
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

        int speed = getSpeed(strength);

        /* The heavy motor is for shocks, a hint is felt better in the light one */
        SDLGamepad.SDL_RumbleGamepad(this.handle, (short) (speed / 2), (short) speed, (int) durationMs);
    }

    /** Makes only a trigger vibrate, in the gamepads that can. */
    void rumbleTrigger(GamepadButton trigger, float strength, long durationMs)
    {
        if (this.handle == 0L)
        {
            return;
        }

        short speed = (short) getSpeed(strength);

        SDLGamepad.SDL_RumbleGamepadTriggers(this.handle, trigger == GamepadButton.LT ? speed : 0, trigger == GamepadButton.RT ? speed : 0, (int) durationMs);
    }

    /**
     * Reads the gyroscope, which is on only while the setting is: a wireless gamepad spends battery on it.
     *
     * @param out radians per second around the axes to the right, up and towards the hands
     * @return whether there is something read
     */
    boolean readGyro(float[] out)
    {
        boolean use = this.handle != 0L && GamepadSettings.isUsingGyro();

        if (use != this.gyro)
        {
            this.gyro = use;

            if (this.handle != 0L && SDLGamepad.SDL_GamepadHasSensor(this.handle, SDLSensor.SDL_SENSOR_GYRO))
            {
                SDLGamepad.SDL_SetGamepadSensorEnabled(this.handle, SDLSensor.SDL_SENSOR_GYRO, use);
            }
        }

        if (!use || !SDLGamepad.SDL_GamepadSensorEnabled(this.handle, SDLSensor.SDL_SENSOR_GYRO))
        {
            return false;
        }

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            FloatBuffer data = stack.mallocFloat(GYRO_AXES);

            if (!SDLGamepad.SDL_GetGamepadSensorData(this.handle, SDLSensor.SDL_SENSOR_GYRO, data))
            {
                return false;
            }

            data.get(0, out, 0, GYRO_AXES);

            return true;
        }
    }

    /** @param color with or without alpha, which is ignored */
    void setLight(int color)
    {
        int rgb = color & 0xFFFFFF;

        if (this.handle != 0L && this.light != rgb)
        {
            this.light = rgb;
            SDLGamepad.SDL_SetGamepadLED(this.handle, (byte) (rgb >> 16), (byte) (rgb >> 8), (byte) rgb);
        }
    }

    /** @return the charge from 0 to 100 while it runs on battery, -1 when it doesn't or can't be known */
    int getBattery()
    {
        if (this.handle == 0L)
        {
            return -1;
        }

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            IntBuffer percent = stack.ints(-1);

            return SDLGamepad.SDL_GetGamepadPowerInfo(this.handle, percent) == SDLPower.SDL_POWERSTATE_ON_BATTERY ? percent.get(0) : -1;
        }
    }

    /** @return the strength from 0 to 1 as the 16 unsigned bits of SDL */
    private static int getSpeed(float strength)
    {
        return Math.round(Math.max(0F, Math.min(1F, strength)) * 0xFFFF);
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

    /** @return what the setting saves for each gamepad, see {@link #getConnected} */
    private static String[] getKeys(int[] ids)
    {
        String[] guids = new String[ids.length];
        String[] keys = new String[ids.length];

        for (int i = 0; i < ids.length; i++)
        {
            guids[i] = getGuid(ids[i]);
        }

        for (int i = 0; i < ids.length; i++)
        {
            String guid = guids[i];

            if (Collections.frequency(Arrays.asList(guids), guid) == 1)
            {
                keys[i] = guid;

                continue;
            }

            /* Not every system tells the port, then it is the order they were connected in */
            String port = SDLGamepad.SDL_GetGamepadPathForID(ids[i]);
            int number = Collections.frequency(Arrays.asList(guids).subList(0, i), guid) + 1;

            keys[i] = guid + PORT_SEPARATOR + (port == null ? number : port);
        }

        return keys;
    }

    /** @return the preferred gamepad, or else one of its model, or else any, or 0 without gamepads */
    private static int pick(int[] ids, String preferred)
    {
        String[] keys = preferred.isEmpty() ? new String[0] : getKeys(ids);
        String model = preferred.split(PORT_SEPARATOR, 2)[0];
        int index = Arrays.asList(keys).indexOf(preferred);

        for (int i = 0; i < keys.length && index < 0; i++)
        {
            index = keys[i].startsWith(model) ? i : -1;
        }

        if (index >= 0)
        {
            return ids[index];
        }

        return ids.length == 0 ? 0 : ids[0];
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

        if (!preferred.equals(this.foundPreferred) || !Arrays.equals(ids, this.foundIds))
        {
            this.foundPreferred = preferred;
            this.foundIds = ids;
            this.found = pick(ids, preferred);
        }

        return this.found;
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
        this.light = -1;
        this.gyro = false;
        this.handle = id == 0 ? 0L : SDLGamepad.SDL_OpenGamepad(id);
        this.detectedStyle = GamepadStyle.XBOX;
        this.buttons.clear();

        if (this.handle != 0L)
        {
            this.detectedStyle = this.detectStyle();
            this.findButtons();
        }
        else if (id != 0)
        {
            LOGGER.warn("Couldn't open the gamepad: {}", SDLError.SDL_GetError());
        }
    }

    /** The button at the bottom says something different in every family. */
    private GamepadStyle detectStyle()
    {
        return switch (SDLGamepad.SDL_GetGamepadButtonLabel(this.handle, SDLGamepad.SDL_GAMEPAD_BUTTON_SOUTH))
        {
            case SDLGamepad.SDL_GAMEPAD_BUTTON_LABEL_CROSS -> GamepadStyle.PLAYSTATION;
            case SDLGamepad.SDL_GAMEPAD_BUTTON_LABEL_B -> GamepadStyle.SWITCH;
            default -> GamepadStyle.XBOX;
        };
    }

    private void findButtons()
    {
        for (GamepadButton button : GamepadButton.values())
        {
            int id = this.getButtonId(button);

            if (id < 0 || SDLGamepad.SDL_GamepadHasButton(this.handle, id))
            {
                this.buttons.add(button);
            }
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
            case P1 -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_PADDLE1;
            case P2 -> SDLGamepad.SDL_GAMEPAD_BUTTON_RIGHT_PADDLE2;
            case P3 -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_PADDLE1;
            case P4 -> SDLGamepad.SDL_GAMEPAD_BUTTON_LEFT_PADDLE2;
            case MISC -> SDLGamepad.SDL_GAMEPAD_BUTTON_MISC1;
            case TOUCHPAD -> SDLGamepad.SDL_GAMEPAD_BUTTON_TOUCHPAD;
            case LT, RT -> -1;
        };
    }
}

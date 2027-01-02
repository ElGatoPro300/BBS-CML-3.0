package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;
import mchorse.bbs_mod.ui.input.GamepadStyle;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reads the connected gamepad through GLFW into a {@link GamepadSnapshot}.
 */
public final class GamepadDevice
{
    /** What GLFW starts the GUID of an XInput gamepad with, "xinput" in hexadecimal. */
    private static final String XINPUT_GUID = "78696e707574";

    private final GamepadSnapshot snapshot = new GamepadSnapshot();
    private GamepadStyle detectedStyle = GamepadStyle.XBOX;
    private int joystick = -1;

    public GamepadSnapshot getSnapshot()
    {
        return this.snapshot;
    }

    /** @return whether there is a gamepad and it could be read; otherwise the snapshot is empty */
    public boolean refresh()
    {
        int joystick = this.find();

        this.use(joystick);

        if (joystick >= 0)
        {
            try (MemoryStack stack = MemoryStack.stackPush())
            {
                GLFWGamepadState state = GLFWGamepadState.malloc(stack);

                if (GLFW.glfwGetGamepadState(joystick, state))
                {
                    this.read(state);

                    return true;
                }
            }
        }

        this.snapshot.clear();

        return false;
    }

    /** @return the name of every connected gamepad by its GUID; two of the same model share it */
    public Map<String, String> getConnected()
    {
        Map<String, String> gamepads = new LinkedHashMap<>();

        for (int joystick = GLFW.GLFW_JOYSTICK_1; joystick <= GLFW.GLFW_JOYSTICK_LAST; joystick++)
        {
            if (GLFW.glfwJoystickIsGamepad(joystick))
            {
                gamepads.putIfAbsent(GLFW.glfwGetJoystickGUID(joystick), GLFW.glfwGetGamepadName(joystick));
            }
        }

        return gamepads;
    }

    /** @return what is written on the buttons, never {@link GamepadStyle#AUTO} */
    public GamepadStyle getStyle()
    {
        GamepadStyle style = GamepadSettings.getStyle();

        return style == GamepadStyle.AUTO ? this.detectedStyle : style;
    }

    /** @return which one of the gamepads that Windows reads through XInput it is, or -1 if it isn't one */
    int getXInputOrdinal()
    {
        int ordinal = -1;

        for (int joystick = GLFW.GLFW_JOYSTICK_1; joystick <= this.joystick; joystick++)
        {
            String guid = GLFW.glfwGetJoystickGUID(joystick);
            boolean xInput = guid != null && guid.startsWith(XINPUT_GUID);

            ordinal += xInput ? 1 : 0;

            if (joystick == this.joystick)
            {
                return xInput ? ordinal : -1;
            }
        }

        return -1;
    }

    private int find()
    {
        String preferred = GamepadSettings.getDevice();
        int first = -1;

        for (int joystick = GLFW.GLFW_JOYSTICK_1; joystick <= GLFW.GLFW_JOYSTICK_LAST; joystick++)
        {
            if (!GLFW.glfwJoystickIsGamepad(joystick))
            {
                continue;
            }

            if (preferred.isEmpty() || preferred.equals(GLFW.glfwGetJoystickGUID(joystick)))
            {
                return joystick;
            }

            first = first < 0 ? joystick : first;
        }

        return first;
    }

    private void use(int joystick)
    {
        if (this.joystick != joystick)
        {
            this.joystick = joystick;
            this.detectedStyle = joystick < 0 ? GamepadStyle.XBOX : GamepadStyle.detect(GLFW.glfwGetGamepadName(joystick), GLFW.glfwGetJoystickGUID(joystick));
        }
    }

    private void read(GLFWGamepadState state)
    {
        this.snapshot.leftX = state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X);
        this.snapshot.leftY = state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y);
        this.snapshot.rightX = state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X);
        this.snapshot.rightY = state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y);

        for (GamepadButton button : GamepadButton.values())
        {
            int id = this.getButtonId(button);

            if (id >= 0)
            {
                this.snapshot.setButton(button, state.buttons(id) == InputCodes.PRESS);
            }
        }

        this.snapshot.setTriggers(
            (state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) + 1F) * 0.5F,
            (state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) + 1F) * 0.5F,
            GamepadSettings.getTriggerThreshold()
        );
    }

    /** @return the GLFW button, or -1 for the triggers, which are axes */
    private int getButtonId(GamepadButton button)
    {
        return switch (button)
        {
            case A -> GLFW.GLFW_GAMEPAD_BUTTON_A;
            case B -> GLFW.GLFW_GAMEPAD_BUTTON_B;
            case X -> GLFW.GLFW_GAMEPAD_BUTTON_X;
            case Y -> GLFW.GLFW_GAMEPAD_BUTTON_Y;
            case LB -> GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER;
            case RB -> GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER;
            case L3 -> GLFW.GLFW_GAMEPAD_BUTTON_LEFT_THUMB;
            case R3 -> GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_THUMB;
            case DPAD_UP -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP;
            case DPAD_DOWN -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN;
            case DPAD_LEFT -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT;
            case DPAD_RIGHT -> GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT;
            case VIEW -> GLFW.GLFW_GAMEPAD_BUTTON_BACK;
            case MENU -> GLFW.GLFW_GAMEPAD_BUTTON_START;
            case LT, RT -> -1;
        };
    }
}

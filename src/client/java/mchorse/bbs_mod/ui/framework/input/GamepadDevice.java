package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadSnapshot;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

/**
 * Reads the connected gamepad through GLFW into a {@link GamepadSnapshot}.
 */
public final class GamepadDevice
{
    private final GamepadSnapshot snapshot = new GamepadSnapshot();

    public GamepadSnapshot getSnapshot()
    {
        return this.snapshot;
    }

    /** @return whether there is a gamepad and it could be read; otherwise the snapshot is empty */
    public boolean refresh()
    {
        int joystick = this.find();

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

    private int find()
    {
        for (int joystick = GLFW.GLFW_JOYSTICK_1; joystick <= GLFW.GLFW_JOYSTICK_LAST; joystick++)
        {
            if (GLFW.glfwJoystickIsGamepad(joystick))
            {
                return joystick;
            }
        }

        return -1;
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
                this.snapshot.setButton(button, state.buttons(id) == GLFW.GLFW_PRESS);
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

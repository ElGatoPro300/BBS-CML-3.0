package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

/**
 * Client adapter that polls the first connected GLFW gamepad for the currently focused
 * BBS window (main or detached), reading all 16 Xbox buttons/triggers and both sticks
 * using the customizable bindings in {@link GamepadSettings}.
 */
public final class GamepadInputController
{
    private static final float PRECISION_MULTIPLIER = 0.35F;

    private final boolean[] prevButtons = new boolean[GamepadButton.values().length];
    private final float[] stickBuf = new float[2];

    private boolean active;
    private float cursorX;
    private float cursorY;
    private int lastOsMouseX = Integer.MIN_VALUE;
    private int lastOsMouseY = Integer.MIN_VALUE;
    private long lastFrameMs;

    public boolean isActive()
    {
        return this.active && BBSSettings.gamepadMode.get();
    }

    public int getCursorX()
    {
        return Math.round(this.cursorX);
    }

    public int getCursorY()
    {
        return Math.round(this.cursorY);
    }

    public void poll(UIBaseMenu menu, int osMouseX, int osMouseY)
    {
        if (!BBSSettings.gamepadMode.get())
        {
            this.reset(menu);

            return;
        }

        if (this.lastOsMouseX != Integer.MIN_VALUE && (osMouseX != this.lastOsMouseX || osMouseY != this.lastOsMouseY))
        {
            this.active = false;
        }

        this.lastOsMouseX = osMouseX;
        this.lastOsMouseY = osMouseY;

        if (!this.isCurrentWindowFocused())
        {
            return;
        }

        int jid = findFirstGamepad();

        if (jid < 0)
        {
            this.active = false;

            return;
        }

        long now = System.currentTimeMillis();
        float dt = this.lastFrameMs == 0L ? 0.016F : Math.min(0.05F, Math.max(0.001F, (now - this.lastFrameMs) / 1000F));
        this.lastFrameMs = now;

        try (MemoryStack stack = MemoryStack.stackPush())
        {
            GLFWGamepadState state = GLFWGamepadState.malloc(stack);

            if (!GLFW.glfwGetGamepadState(jid, state))
            {
                return;
            }

            float deadzone = GamepadSettings.getDeadzone();
            float threshold = GamepadSettings.getTriggerThreshold();
            boolean precision = this.isPrecisionHeld(state, threshold);

            GamepadInputMath.shapeStick(
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
                deadzone,
                this.stickBuf
            );

            if (this.stickBuf[0] != 0F || this.stickBuf[1] != 0F)
            {
                float speed = GamepadSettings.getCursorSpeed() * (precision ? PRECISION_MULTIPLIER : 1F);

                this.ensureActive(menu, osMouseX, osMouseY);
                this.cursorX = GamepadInputMath.clampCoord(this.cursorX + this.stickBuf[0] * speed * dt, menu.width);
                this.cursorY = GamepadInputMath.clampCoord(this.cursorY + this.stickBuf[1] * speed * dt, menu.height);
            }

            int cx = this.active ? this.getCursorX() : osMouseX;
            int cy = this.active ? this.getCursorY() : osMouseY;

            GamepadInputMath.shapeStick(
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X),
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y),
                deadzone,
                this.stickBuf
            );

            if (this.stickBuf[0] != 0F || this.stickBuf[1] != 0F)
            {
                float scrollSpeed = GamepadSettings.getScrollSpeed() * (precision ? PRECISION_MULTIPLIER : 1F);
                double h = -this.stickBuf[0] * scrollSpeed * dt;
                double v = -this.stickBuf[1] * scrollSpeed * dt;

                menu.mouseScrolled(cx, cy, h, v);
            }

            for (GamepadButton button : GamepadButton.values())
            {
                this.handleButton(menu, state, button, threshold, cx, cy, osMouseX, osMouseY);
            }
        }
    }

    public void renderCursor(UIBaseMenu menu)
    {
        if (!this.isActive())
        {
            return;
        }

        int x = this.getCursorX();
        int y = this.getCursorY();
        int accent = BBSSettings.primaryColor(Colors.A100);

        menu.context.batcher.box(x - 5, y - 1, x + 6, y + 2, accent);
        menu.context.batcher.box(x - 1, y - 5, x + 2, y + 6, accent);
        menu.context.batcher.box(x - 4, y, x + 5, y + 1, Colors.WHITE);
        menu.context.batcher.box(x, y - 4, x + 1, y + 5, Colors.WHITE);
    }

    private void handleButton(UIBaseMenu menu, GLFWGamepadState state, GamepadButton button, float threshold, int cx, int cy, int osMouseX, int osMouseY)
    {
        boolean down = readButton(state, button, threshold);
        int ordinal = button.ordinal();
        boolean wasDown = this.prevButtons[ordinal];

        this.prevButtons[ordinal] = down;

        if (down == wasDown)
        {
            return;
        }

        GamepadAction action = GamepadSettings.getAction(button);

        if (action == GamepadAction.NONE || action == GamepadAction.PRECISION)
        {
            return;
        }

        if (down)
        {
            this.ensureActive(menu, osMouseX, osMouseY);
            cx = this.getCursorX();
            cy = this.getCursorY();
        }

        this.dispatchAction(menu, action, down, cx, cy);
    }

    private void dispatchAction(UIBaseMenu menu, GamepadAction action, boolean down, int cx, int cy)
    {
        switch (action)
        {
            case LEFT_CLICK ->
            {
                if (down) menu.mouseClicked(cx, cy, 0);
                else menu.mouseReleased(cx, cy, 0);
            }
            case RIGHT_CLICK ->
            {
                if (down) menu.mouseClicked(cx, cy, 1);
                else menu.mouseReleased(cx, cy, 1);
            }
            case MIDDLE_CLICK ->
            {
                if (down) menu.mouseClicked(cx, cy, 2);
                else menu.mouseReleased(cx, cy, 2);
            }
            case ESCAPE ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_ESCAPE, 0, GLFW.GLFW_PRESS, 0);
            }
            case SPACE ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_SPACE, 0, GLFW.GLFW_PRESS, 0);
            }
            case ENTER ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_ENTER, 0, GLFW.GLFW_PRESS, 0);
            }
            case BACK ->
            {
                if (down && !menu.mouseClicked(cx, cy, 3))
                {
                    menu.handleKey(GLFW.GLFW_KEY_LEFT, 0, GLFW.GLFW_PRESS, 0);
                }
            }
            case FORWARD ->
            {
                if (down && !menu.mouseClicked(cx, cy, 4))
                {
                    menu.handleKey(GLFW.GLFW_KEY_RIGHT, 0, GLFW.GLFW_PRESS, 0);
                }
            }
            case ARROW_UP ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_UP, 0, GLFW.GLFW_PRESS, 0);
            }
            case ARROW_DOWN ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_DOWN, 0, GLFW.GLFW_PRESS, 0);
            }
            case DELETE ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_DELETE, 0, GLFW.GLFW_PRESS, 0);
            }
            default -> {}
        }
    }

    private boolean isPrecisionHeld(GLFWGamepadState state, float threshold)
    {
        for (GamepadButton button : GamepadButton.values())
        {
            if (GamepadSettings.getAction(button) == GamepadAction.PRECISION && readButton(state, button, threshold))
            {
                return true;
            }
        }

        return false;
    }

    private static boolean readButton(GLFWGamepadState state, GamepadButton button, float threshold)
    {
        return switch (button)
        {
            case A -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_A) == GLFW.GLFW_PRESS;
            case B -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_B) == GLFW.GLFW_PRESS;
            case X -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_X) == GLFW.GLFW_PRESS;
            case Y -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_Y) == GLFW.GLFW_PRESS;
            case LB -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER) == GLFW.GLFW_PRESS;
            case RB -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER) == GLFW.GLFW_PRESS;
            case LT -> (state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_TRIGGER) + 1F) * 0.5F >= threshold;
            case RT -> (state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_TRIGGER) + 1F) * 0.5F >= threshold;
            case L3 -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_LEFT_THUMB) == GLFW.GLFW_PRESS;
            case R3 -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_THUMB) == GLFW.GLFW_PRESS;
            case DPAD_UP -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_UP) == GLFW.GLFW_PRESS;
            case DPAD_DOWN -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_DOWN) == GLFW.GLFW_PRESS;
            case DPAD_LEFT -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_LEFT) == GLFW.GLFW_PRESS;
            case DPAD_RIGHT -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_DPAD_RIGHT) == GLFW.GLFW_PRESS;
            case VIEW -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_BACK) == GLFW.GLFW_PRESS;
            case MENU -> state.buttons(GLFW.GLFW_GAMEPAD_BUTTON_START) == GLFW.GLFW_PRESS;
        };
    }

    private void ensureActive(UIBaseMenu menu, int osMouseX, int osMouseY)
    {
        if (!this.active)
        {
            this.cursorX = osMouseX >= 0 && osMouseX < menu.width ? osMouseX : menu.width / 2F;
            this.cursorY = osMouseY >= 0 && osMouseY < menu.height ? osMouseY : menu.height / 2F;
            this.active = true;
        }
    }

    private void reset(UIBaseMenu menu)
    {
        if (this.active)
        {
            int cx = this.getCursorX();
            int cy = this.getCursorY();

            for (GamepadButton button : GamepadButton.values())
            {
                if (this.prevButtons[button.ordinal()])
                {
                    GamepadAction action = GamepadSettings.getAction(button);

                    if (action == GamepadAction.LEFT_CLICK || action == GamepadAction.RIGHT_CLICK || action == GamepadAction.MIDDLE_CLICK)
                    {
                        this.dispatchAction(menu, action, false, cx, cy);
                    }
                }
            }
        }

        this.active = false;
        this.lastFrameMs = 0L;

        for (int i = 0; i < this.prevButtons.length; i++)
        {
            this.prevButtons[i] = false;
        }
    }

    private boolean isCurrentWindowFocused()
    {
        long handle = BBSModClient.getWindows().inputHandle();

        if (handle == 0L)
        {
            handle = Window.getWindow();
        }

        return handle != 0L && GLFW.glfwGetWindowAttrib(handle, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE;
    }

    private static int findFirstGamepad()
    {
        for (int jid = GLFW.GLFW_JOYSTICK_1; jid <= GLFW.GLFW_JOYSTICK_LAST; jid++)
        {
            if (GLFW.glfwJoystickPresent(jid) && GLFW.glfwJoystickIsGamepad(jid))
            {
                return jid;
            }
        }

        return -1;
    }
}

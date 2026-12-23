package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadInputMath;
import mchorse.bbs_mod.utils.colors.Colors;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryStack;

/**
 * Client adapter that polls the first connected GLFW gamepad for the currently focused
 * BBS window (main or detached) and drives a virtual cursor + common UI actions.
 */
public final class GamepadInputController
{
    private final boolean[] prevButtons = new boolean[GLFW.GLFW_GAMEPAD_BUTTON_LAST + 1];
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

            GamepadInputMath.shapeStick(
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_X),
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_LEFT_Y),
                GamepadInputMath.STICK_DEADZONE,
                this.stickBuf
            );

            if (this.stickBuf[0] != 0F || this.stickBuf[1] != 0F)
            {
                this.ensureActive(menu, osMouseX, osMouseY);
                this.cursorX = GamepadInputMath.clampCoord(this.cursorX + this.stickBuf[0] * GamepadInputMath.CURSOR_SPEED_PX_PER_SEC * dt, menu.width);
                this.cursorY = GamepadInputMath.clampCoord(this.cursorY + this.stickBuf[1] * GamepadInputMath.CURSOR_SPEED_PX_PER_SEC * dt, menu.height);
            }

            int cx = this.active ? this.getCursorX() : osMouseX;
            int cy = this.active ? this.getCursorY() : osMouseY;

            GamepadInputMath.shapeStick(
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_X),
                state.axes(GLFW.GLFW_GAMEPAD_AXIS_RIGHT_Y),
                GamepadInputMath.STICK_DEADZONE,
                this.stickBuf
            );

            if (this.stickBuf[0] != 0F || this.stickBuf[1] != 0F)
            {
                double h = -this.stickBuf[0] * GamepadInputMath.SCROLL_SPEED_PER_SEC * dt;
                double v = -this.stickBuf[1] * GamepadInputMath.SCROLL_SPEED_PER_SEC * dt;

                menu.mouseScrolled(cx, cy, h, v);
            }

            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_A, cx, cy, osMouseX, osMouseY);
            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_X, cx, cy, osMouseX, osMouseY);
            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_B, cx, cy, osMouseX, osMouseY);
            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_Y, cx, cy, osMouseX, osMouseY);
            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER, cx, cy, osMouseX, osMouseY);
            this.handleButton(menu, state, GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER, cx, cy, osMouseX, osMouseY);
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

    private void handleButton(UIBaseMenu menu, GLFWGamepadState state, int button, int cx, int cy, int osMouseX, int osMouseY)
    {
        boolean down = state.buttons(button) == GLFW.GLFW_PRESS;
        boolean wasDown = this.prevButtons[button];

        this.prevButtons[button] = down;

        if (down == wasDown)
        {
            return;
        }

        if (down)
        {
            this.ensureActive(menu, osMouseX, osMouseY);
            cx = this.getCursorX();
            cy = this.getCursorY();
        }

        switch (button)
        {
            case GLFW.GLFW_GAMEPAD_BUTTON_A ->
            {
                if (down) menu.mouseClicked(cx, cy, 0);
                else menu.mouseReleased(cx, cy, 0);
            }
            case GLFW.GLFW_GAMEPAD_BUTTON_X ->
            {
                if (down) menu.mouseClicked(cx, cy, 1);
                else menu.mouseReleased(cx, cy, 1);
            }
            case GLFW.GLFW_GAMEPAD_BUTTON_B ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_ESCAPE, 0, GLFW.GLFW_PRESS, 0);
            }
            case GLFW.GLFW_GAMEPAD_BUTTON_Y ->
            {
                if (down) menu.handleKey(GLFW.GLFW_KEY_SPACE, 0, GLFW.GLFW_PRESS, 0);
            }
            case GLFW.GLFW_GAMEPAD_BUTTON_LEFT_BUMPER ->
            {
                if (down && !menu.mouseClicked(cx, cy, 3))
                {
                    menu.handleKey(GLFW.GLFW_KEY_LEFT, 0, GLFW.GLFW_PRESS, 0);
                }
            }
            case GLFW.GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER ->
            {
                if (down && !menu.mouseClicked(cx, cy, 4))
                {
                    menu.handleKey(GLFW.GLFW_KEY_RIGHT, 0, GLFW.GLFW_PRESS, 0);
                }
            }
            default -> {}
        }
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

            if (this.prevButtons[GLFW.GLFW_GAMEPAD_BUTTON_A])
            {
                menu.mouseReleased(cx, cy, 0);
            }

            if (this.prevButtons[GLFW.GLFW_GAMEPAD_BUTTON_X])
            {
                menu.mouseReleased(cx, cy, 1);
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

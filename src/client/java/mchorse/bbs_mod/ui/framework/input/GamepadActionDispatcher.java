package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.VirtualInputState;
import mchorse.bbs_mod.ui.textures.UITextureBrowser;

import org.lwjgl.glfw.GLFW;

/**
 * Sends the actions of a gamepad to a menu as the mouse and key events it already understands.
 *
 * <p>Every press has its release and is held in the {@link VirtualInputState} in between, so
 * whatever asks whether a button or a key is down gets the same answer as with real hardware.</p>
 */
final class GamepadActionDispatcher
{
    private static final int MOUSE_BACK = 3;
    private static final int MOUSE_FORWARD = 4;

    private final VirtualInputState state;

    GamepadActionDispatcher(VirtualInputState state)
    {
        this.state = state;
    }

    void press(UIBaseMenu menu, GamepadAction action, int x, int y)
    {
        int button = this.getMouseButton(action);

        if (button >= 0)
        {
            if (this.state.pressButton(button))
            {
                menu.mouseClicked(x, y, button);
            }

            return;
        }

        int navigation = this.getNavigationButton(action);

        if (navigation >= 0 && this.isOverTextureBrowser(menu, x, y))
        {
            menu.mouseClicked(x, y, navigation);
            menu.mouseReleased(x, y, navigation);

            return;
        }

        int key = this.getKey(action);

        if (key >= 0 && this.state.pressKey(key))
        {
            menu.handleKey(key, 0, GLFW.GLFW_PRESS, 0);
        }
    }

    void repeat(UIBaseMenu menu, GamepadAction action)
    {
        int key = this.getKey(action);

        if (key >= 0 && this.state.isKeyHeld(key))
        {
            menu.handleKey(key, 0, GLFW.GLFW_REPEAT, 0);
        }
    }

    void release(UIBaseMenu menu, GamepadAction action, int x, int y)
    {
        int button = this.getMouseButton(action);

        if (button >= 0)
        {
            if (this.state.releaseButton(button))
            {
                menu.mouseReleased(x, y, button);
            }

            return;
        }

        int key = this.getKey(action);

        if (key >= 0 && this.state.releaseKey(key))
        {
            menu.handleKey(key, 0, GLFW.GLFW_RELEASE, 0);
        }
    }

    private boolean isOverTextureBrowser(UIBaseMenu menu, int x, int y)
    {
        for (UITextureBrowser browser : menu.getRoot().getChildren(UITextureBrowser.class))
        {
            if (browser.canBeSeen() && browser.area.isInside(x, y))
            {
                return true;
            }
        }

        return false;
    }

    private int getMouseButton(GamepadAction action)
    {
        return switch (action)
        {
            case LEFT_CLICK -> GLFW.GLFW_MOUSE_BUTTON_LEFT;
            case RIGHT_CLICK -> GLFW.GLFW_MOUSE_BUTTON_RIGHT;
            case MIDDLE_CLICK -> GLFW.GLFW_MOUSE_BUTTON_MIDDLE;
            default -> -1;
        };
    }

    private int getNavigationButton(GamepadAction action)
    {
        return switch (action)
        {
            case BACK -> MOUSE_BACK;
            case FORWARD -> MOUSE_FORWARD;
            default -> -1;
        };
    }

    private int getKey(GamepadAction action)
    {
        return switch (action)
        {
            case ESCAPE -> GLFW.GLFW_KEY_ESCAPE;
            case SPACE -> GLFW.GLFW_KEY_SPACE;
            case ENTER -> GLFW.GLFW_KEY_ENTER;
            case BACK -> GLFW.GLFW_KEY_LEFT;
            case FORWARD -> GLFW.GLFW_KEY_RIGHT;
            case ARROW_UP -> GLFW.GLFW_KEY_UP;
            case ARROW_DOWN -> GLFW.GLFW_KEY_DOWN;
            case DELETE -> GLFW.GLFW_KEY_DELETE;
            default -> -1;
        };
    }
}

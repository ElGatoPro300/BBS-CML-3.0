package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.VirtualInputState;
import mchorse.bbs_mod.ui.textures.UITextureBrowser;
import mchorse.bbs_mod.ui.utils.keys.InputCodes;
import mchorse.bbs_mod.ui.utils.keys.KeyCombo;
import mchorse.bbs_mod.ui.utils.keys.KeybindSettings;

import java.util.List;

/**
 * Sends the bindings of a gamepad to a menu as the mouse and key events it already understands.
 *
 * <p>Every press has its release and is held in the {@link VirtualInputState} in between, so
 * whatever asks whether a button or a key is down gets the same answer as with real hardware.</p>
 */
final class GamepadActionDispatcher
{
    private static final int MOUSE_BACK = 3;
    private static final int MOUSE_FORWARD = 4;

    private final VirtualInputState state;

    /**
     * What a press turned into, to repeat it and to let go of the very same thing.
     *
     * @param key main key, or a mouse button when negative, as in {@link KeyCombo}; {@code null} for none
     * @param scroll notches of the wheel, sent again on every repeat
     */
    record Press(GamepadBinding binding, Integer key, List<Integer> modifiers, int scroll)
    {}

    GamepadActionDispatcher(VirtualInputState state)
    {
        this.state = state;
    }

    Press press(UIBaseMenu menu, GamepadBinding binding, int x, int y)
    {
        Press press = this.resolve(menu, binding, x, y);

        for (int modifier : press.modifiers)
        {
            this.state.pressKey(modifier);
        }

        this.scroll(menu, press, x, y);

        if (press.key != null)
        {
            if (press.key <= 0)
            {
                if (this.state.pressButton(-press.key))
                {
                    menu.mouseClicked(x, y, -press.key);
                }
            }
            else if (this.state.pressKey(press.key))
            {
                menu.handleKey(press.key, 0, InputCodes.PRESS, 0);
            }
        }

        return press;
    }

    /** Presses a key and lets go of it. */
    void tap(UIBaseMenu menu, int key)
    {
        if (this.state.pressKey(key))
        {
            menu.handleKey(key, 0, InputCodes.PRESS, 0);
        }

        if (this.state.releaseKey(key))
        {
            menu.handleKey(key, 0, InputCodes.RELEASE, 0);
        }
    }

    void repeat(UIBaseMenu menu, Press press, int x, int y)
    {
        this.scroll(menu, press, x, y);

        if (press.key != null && press.key > 0)
        {
            menu.handleKey(press.key, 0, InputCodes.REPEAT, 0);
        }
    }

    void release(UIBaseMenu menu, Press press, int x, int y)
    {
        if (press.key != null)
        {
            if (press.key <= 0)
            {
                if (this.state.releaseButton(-press.key))
                {
                    menu.mouseReleased(x, y, -press.key);
                }
            }
            else if (this.state.releaseKey(press.key))
            {
                menu.handleKey(press.key, 0, InputCodes.RELEASE, 0);
            }
        }

        for (int modifier : press.modifiers)
        {
            this.state.releaseKey(modifier);
        }
    }

    private void scroll(UIBaseMenu menu, Press press, int x, int y)
    {
        if (press.scroll != 0)
        {
            menu.mouseScrolled(x, y, 0D, press.scroll);
        }
    }

    private Press resolve(UIBaseMenu menu, GamepadBinding binding, int x, int y)
    {
        if (binding.shortcut() != null)
        {
            KeyCombo combo = KeybindSettings.getCombo(binding.shortcut());

            if (combo == null || combo.keys.isEmpty())
            {
                return new Press(binding, null, List.of(), 0);
            }

            return new Press(binding, combo.getMainKey(), List.copyOf(combo.keys.subList(1, combo.keys.size())), 0);
        }

        int scroll = binding.is(GamepadAction.SCROLL_UP) ? 1 : (binding.is(GamepadAction.SCROLL_DOWN) ? -1 : 0);

        return new Press(binding, this.getKey(menu, binding.action(), x, y), List.of(), scroll);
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

    private Integer getKey(UIBaseMenu menu, GamepadAction action, int x, int y)
    {
        return switch (action)
        {
            case LEFT_CLICK -> -InputCodes.MOUSE_BUTTON_LEFT;
            case RIGHT_CLICK -> -InputCodes.MOUSE_BUTTON_RIGHT;
            case MIDDLE_CLICK -> -InputCodes.MOUSE_BUTTON_MIDDLE;
            case ESCAPE -> InputCodes.KEY_ESCAPE;
            case SPACE -> InputCodes.KEY_SPACE;
            case ENTER -> InputCodes.KEY_ENTER;
            /* The texture browser is the one that goes through its history with the side buttons of the mouse */
            case BACK -> this.isOverTextureBrowser(menu, x, y) ? -MOUSE_BACK : InputCodes.KEY_LEFT;
            case FORWARD -> this.isOverTextureBrowser(menu, x, y) ? -MOUSE_FORWARD : InputCodes.KEY_RIGHT;
            case ARROW_UP -> InputCodes.KEY_UP;
            case ARROW_DOWN -> InputCodes.KEY_DOWN;
            case DELETE -> InputCodes.KEY_DELETE;
            case HOLD_SHIFT -> InputCodes.KEY_LEFT_SHIFT;
            case HOLD_CONTROL -> InputCodes.KEY_LEFT_CONTROL;
            case HOLD_ALT -> InputCodes.KEY_LEFT_ALT;
            default -> null;
        };
    }
}

package mchorse.bbs_mod.ui.utils.keys;

import java.util.Arrays;

/**
 * Translates Minecraft 26.3's SDL3 input into BBS's {@link InputCodes} and back.
 *
 * <p>Since 26.3 key events carry SDL scancodes (USB HID usages), mouse buttons are
 * numbered from 1 with right as 3, modifiers use SDL's per-side bits and repeats are
 * reported as -1. BBS keeps its GLFW-valued codes so saved keybinds and form hotkeys
 * stay valid; every engine input is translated at the boundary.</p>
 */
public final class SdlInput
{
    private static final int SDL_SCANCODES = 512;

    /* SDL modifier bits, left and right side each */
    private static final int SDL_MOD_SHIFT = 0x0003;
    private static final int SDL_MOD_CONTROL = 0x00C0;
    private static final int SDL_MOD_ALT = 0x0300;
    private static final int SDL_MOD_SUPER = 0x0C00;
    private static final int SDL_MOD_NUM_LOCK = 0x1000;
    private static final int SDL_MOD_CAPS_LOCK = 0x2000;

    private static final int SDL_REPEAT = -1;

    /* SDL_SCANCODE_KP_DECIMAL, which some layouts report for the keypad decimal key */
    private static final int SDL_KP_DECIMAL = 220;

    private static final int[] FROM_SDL = new int[SDL_SCANCODES];
    private static final int[] TO_SDL = new int[InputCodes.KEY_LAST + 1];

    static
    {
        Arrays.fill(FROM_SDL, InputCodes.KEY_UNKNOWN);
        Arrays.fill(TO_SDL, 0);

        for (int i = 0; i < 26; i++)
        {
            map(4 + i, InputCodes.KEY_A + i);
        }

        for (int i = 0; i < 9; i++)
        {
            map(30 + i, InputCodes.KEY_1 + i);
            map(89 + i, InputCodes.KEY_KP_1 + i);
        }

        for (int i = 0; i < 12; i++)
        {
            map(58 + i, InputCodes.KEY_F1 + i);
            map(104 + i, InputCodes.KEY_F13 + i);
        }

        map(39, InputCodes.KEY_0);
        map(40, InputCodes.KEY_ENTER);
        map(41, InputCodes.KEY_ESCAPE);
        map(42, InputCodes.KEY_BACKSPACE);
        map(43, InputCodes.KEY_TAB);
        map(44, InputCodes.KEY_SPACE);
        map(45, InputCodes.KEY_MINUS);
        map(46, InputCodes.KEY_EQUAL);
        map(47, InputCodes.KEY_LEFT_BRACKET);
        map(48, InputCodes.KEY_RIGHT_BRACKET);
        map(49, InputCodes.KEY_BACKSLASH);
        map(51, InputCodes.KEY_SEMICOLON);
        map(52, InputCodes.KEY_APOSTROPHE);
        map(53, InputCodes.KEY_GRAVE_ACCENT);
        map(54, InputCodes.KEY_COMMA);
        map(55, InputCodes.KEY_PERIOD);
        map(56, InputCodes.KEY_SLASH);
        map(57, InputCodes.KEY_CAPS_LOCK);
        map(70, InputCodes.KEY_PRINT_SCREEN);
        map(71, InputCodes.KEY_SCROLL_LOCK);
        map(72, InputCodes.KEY_PAUSE);
        map(73, InputCodes.KEY_INSERT);
        map(74, InputCodes.KEY_HOME);
        map(75, InputCodes.KEY_PAGE_UP);
        map(76, InputCodes.KEY_DELETE);
        map(77, InputCodes.KEY_END);
        map(78, InputCodes.KEY_PAGE_DOWN);
        map(79, InputCodes.KEY_RIGHT);
        map(80, InputCodes.KEY_LEFT);
        map(81, InputCodes.KEY_DOWN);
        map(82, InputCodes.KEY_UP);
        map(83, InputCodes.KEY_NUM_LOCK);
        map(84, InputCodes.KEY_KP_DIVIDE);
        map(85, InputCodes.KEY_KP_MULTIPLY);
        map(86, InputCodes.KEY_KP_SUBTRACT);
        map(87, InputCodes.KEY_KP_ADD);
        map(88, InputCodes.KEY_KP_ENTER);
        map(98, InputCodes.KEY_KP_0);
        map(99, InputCodes.KEY_KP_DECIMAL);
        map(100, InputCodes.KEY_WORLD_1);
        map(101, InputCodes.KEY_MENU);
        map(103, InputCodes.KEY_KP_EQUAL);
        map(224, InputCodes.KEY_LEFT_CONTROL);
        map(225, InputCodes.KEY_LEFT_SHIFT);
        map(226, InputCodes.KEY_LEFT_ALT);
        map(227, InputCodes.KEY_LEFT_SUPER);
        map(228, InputCodes.KEY_RIGHT_CONTROL);
        map(229, InputCodes.KEY_RIGHT_SHIFT);
        map(230, InputCodes.KEY_RIGHT_ALT);
        map(231, InputCodes.KEY_RIGHT_SUPER);

        FROM_SDL[SDL_KP_DECIMAL] = InputCodes.KEY_KP_DECIMAL;
    }

    private static void map(int scancode, int key)
    {
        FROM_SDL[scancode] = key;
        TO_SDL[key] = scancode;
    }

    /** SDL scancode (the engine's key code since 26.3) to a BBS key code. */
    public static int toKey(int scancode)
    {
        return scancode >= 0 && scancode < FROM_SDL.length ? FROM_SDL[scancode] : InputCodes.KEY_UNKNOWN;
    }

    /** BBS key code to an SDL scancode, or 0 (SDL_SCANCODE_UNKNOWN) when it has none. */
    public static int toScancode(int key)
    {
        return key >= 0 && key < TO_SDL.length ? TO_SDL[key] : 0;
    }

    /** SDL mouse button (left 1, middle 2, right 3) to a BBS button (left 0, right 1, middle 2). */
    public static int toButton(int button)
    {
        return switch (button)
        {
            case 1 -> InputCodes.MOUSE_BUTTON_LEFT;
            case 2 -> InputCodes.MOUSE_BUTTON_MIDDLE;
            case 3 -> InputCodes.MOUSE_BUTTON_RIGHT;
            default -> button - 1;
        };
    }

    public static int toSdlButton(int button)
    {
        return switch (button)
        {
            case InputCodes.MOUSE_BUTTON_LEFT -> 1;
            case InputCodes.MOUSE_BUTTON_MIDDLE -> 2;
            case InputCodes.MOUSE_BUTTON_RIGHT -> 3;
            default -> button + 1;
        };
    }

    public static int toModifiers(int modifiers)
    {
        int result = 0;

        if ((modifiers & SDL_MOD_SHIFT) != 0) result |= InputCodes.MOD_SHIFT;
        if ((modifiers & SDL_MOD_CONTROL) != 0) result |= InputCodes.MOD_CONTROL;
        if ((modifiers & SDL_MOD_ALT) != 0) result |= InputCodes.MOD_ALT;
        if ((modifiers & SDL_MOD_SUPER) != 0) result |= InputCodes.MOD_SUPER;
        if ((modifiers & SDL_MOD_CAPS_LOCK) != 0) result |= InputCodes.MOD_CAPS_LOCK;
        if ((modifiers & SDL_MOD_NUM_LOCK) != 0) result |= InputCodes.MOD_NUM_LOCK;

        return result;
    }

    public static int toAction(int action)
    {
        return action == SDL_REPEAT ? InputCodes.REPEAT : action;
    }

    private SdlInput()
    {}
}

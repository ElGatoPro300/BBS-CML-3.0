package mchorse.bbs_mod.ui.input;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Bindings a gamepad comes with: one per button, and another one for when the modifier is held.
 */
public final class GamepadLayout
{
    private static final Map<GamepadContext, GamepadLayout> DEFAULTS = new EnumMap<>(GamepadContext.class);

    /** Actions of the ring, clockwise from the top. */
    private static final List<GamepadBinding> RADIAL = List.of(
        GamepadBinding.shortcut("all/plause"),
        GamepadBinding.shortcut("all/redo"),
        GamepadBinding.shortcut("all/paste"),
        GamepadBinding.shortcut("film_controller/start_recording"),
        GamepadBinding.shortcut("all/save"),
        GamepadBinding.shortcut("camera/flight"),
        GamepadBinding.shortcut("all/copy"),
        GamepadBinding.shortcut("all/undo")
    );
    public static final int RADIAL_SLOTS = RADIAL.size();

    private final Map<GamepadButton, GamepadBinding> plain = new EnumMap<>(GamepadButton.class);
    private final Map<GamepadButton, GamepadBinding> combined = new EnumMap<>(GamepadButton.class);

    static
    {
        DEFAULTS.put(GamepadContext.INTERFACE, new GamepadLayout()
            .plain(GamepadButton.A, GamepadAction.LEFT_CLICK)
            .plain(GamepadButton.B, GamepadAction.ESCAPE)
            .plain(GamepadButton.X, GamepadAction.RIGHT_CLICK)
            .plain(GamepadButton.Y, GamepadAction.SPACE)
            .plain(GamepadButton.LB, GamepadAction.MODIFIER)
            .plain(GamepadButton.RB, GamepadAction.HOLD_CONTROL)
            .plain(GamepadButton.LT, GamepadAction.PRECISION)
            .plain(GamepadButton.RT, GamepadAction.FLY_CAMERA)
            .plain(GamepadButton.L3, GamepadAction.MIDDLE_CLICK)
            .plain(GamepadButton.R3, GamepadAction.RADIAL_MENU)
            .plain(GamepadButton.DPAD_UP, GamepadAction.NAVIGATE_UP)
            .plain(GamepadButton.DPAD_DOWN, GamepadAction.NAVIGATE_DOWN)
            .plain(GamepadButton.DPAD_LEFT, GamepadAction.NAVIGATE_LEFT)
            .plain(GamepadButton.DPAD_RIGHT, GamepadAction.NAVIGATE_RIGHT)
            .plain(GamepadButton.VIEW, GamepadAction.DELETE)
            .plain(GamepadButton.MENU, GamepadAction.ESCAPE)
            .combined(GamepadButton.A, "all/confirm")
            .combined(GamepadButton.X, "all/copy")
            .combined(GamepadButton.Y, "all/paste")
            .combined(GamepadButton.LT, "all/undo")
            .combined(GamepadButton.RT, "all/redo")
            .combined(GamepadButton.DPAD_UP, GamepadAction.ARROW_UP)
            .combined(GamepadButton.DPAD_DOWN, GamepadAction.ARROW_DOWN)
            .combined(GamepadButton.DPAD_LEFT, GamepadAction.BACK)
            .combined(GamepadButton.DPAD_RIGHT, GamepadAction.FORWARD)
            .combined(GamepadButton.VIEW, "all/cut")
            .combined(GamepadButton.MENU, "all/save"));

        DEFAULTS.put(GamepadContext.TIMELINE, new GamepadLayout()
            .plain(GamepadButton.DPAD_UP, GamepadAction.ARROW_UP)
            .plain(GamepadButton.DPAD_DOWN, GamepadAction.ARROW_DOWN)
            .plain(GamepadButton.DPAD_LEFT, GamepadAction.BACK)
            .plain(GamepadButton.DPAD_RIGHT, GamepadAction.FORWARD)
            .combined(GamepadButton.A, "film_controller/insert_frame")
            .combined(GamepadButton.DPAD_LEFT, "camera/prev_clip")
            .combined(GamepadButton.DPAD_RIGHT, "camera/next_clip")
            .combined(GamepadButton.DPAD_UP, "keyframes/select_next")
            .combined(GamepadButton.DPAD_DOWN, "keyframes/select_prev"));

        DEFAULTS.put(GamepadContext.FLIGHT, new GamepadLayout()
            .plain(GamepadButton.A, GamepadAction.FLY_UP)
            .plain(GamepadButton.B, "camera/flight")
            .plain(GamepadButton.X, GamepadAction.FLY_DOWN)
            .plain(GamepadButton.Y, GamepadAction.NONE)
            .plain(GamepadButton.LB, GamepadAction.HOLD_ALT)
            .plain(GamepadButton.RB, GamepadAction.HOLD_CONTROL)
            .plain(GamepadButton.LT, GamepadAction.FLY_DOWN)
            .plain(GamepadButton.RT, GamepadAction.FLY_UP)
            .plain(GamepadButton.L3, GamepadAction.NONE)
            .plain(GamepadButton.R3, GamepadAction.RADIAL_MENU)
            .plain(GamepadButton.DPAD_UP, GamepadAction.SCROLL_UP)
            .plain(GamepadButton.DPAD_DOWN, GamepadAction.SCROLL_DOWN)
            .plain(GamepadButton.VIEW, GamepadAction.NONE)
            .plain(GamepadButton.MENU, "camera/flight")
            .plain(GamepadButton.TOUCHPAD, GamepadAction.STOP_GYRO));

        DEFAULTS.put(GamepadContext.ACTOR, new GamepadLayout()
            .plain(GamepadButton.A, GamepadAction.SPACE)
            .plain(GamepadButton.B, GamepadAction.HOLD_SHIFT)
            .plain(GamepadButton.X, GamepadAction.STICK_MODE)
            .plain(GamepadButton.Y, GamepadAction.NONE)
            .plain(GamepadButton.LB, GamepadAction.SLOT_PREVIOUS)
            .plain(GamepadButton.RB, GamepadAction.SLOT_NEXT)
            .plain(GamepadButton.LT, GamepadAction.RIGHT_CLICK)
            .plain(GamepadButton.RT, GamepadAction.LEFT_CLICK)
            .plain(GamepadButton.L3, GamepadAction.SPRINT)
            .plain(GamepadButton.R3, GamepadAction.RADIAL_MENU)
            .plain(GamepadButton.DPAD_UP, GamepadAction.NONE)
            .plain(GamepadButton.DPAD_DOWN, GamepadAction.NONE)
            .plain(GamepadButton.DPAD_LEFT, GamepadAction.NONE)
            .plain(GamepadButton.DPAD_RIGHT, GamepadAction.NONE)
            .plain(GamepadButton.VIEW, "film_controller/start_recording")
            .plain(GamepadButton.MENU, "film_controller/toggle_control")
            .plain(GamepadButton.TOUCHPAD, GamepadAction.STOP_GYRO));
    }

    public static GamepadLayout getDefault(GamepadContext context)
    {
        return DEFAULTS.get(context);
    }

    public static GamepadBinding getRadial(int slot)
    {
        return RADIAL.get(slot);
    }

    private GamepadLayout()
    {}

    /** Buttons without a binding do nothing in the interface, and the same as in the interface elsewhere. */
    public GamepadBinding getPlain(GamepadButton button, GamepadContext context)
    {
        return this.plain.getOrDefault(button, context == GamepadContext.INTERFACE ? GamepadBinding.NONE : GamepadBinding.INHERIT);
    }

    public GamepadBinding getCombined(GamepadButton button)
    {
        return this.combined.getOrDefault(button, GamepadBinding.INHERIT);
    }

    private GamepadLayout plain(GamepadButton button, GamepadAction action)
    {
        this.plain.put(button, GamepadBinding.of(action));

        return this;
    }

    private GamepadLayout plain(GamepadButton button, String shortcut)
    {
        this.plain.put(button, GamepadBinding.shortcut(shortcut));

        return this;
    }

    private GamepadLayout combined(GamepadButton button, GamepadAction action)
    {
        this.combined.put(button, GamepadBinding.of(action));

        return this;
    }

    private GamepadLayout combined(GamepadButton button, String shortcut)
    {
        this.combined.put(button, GamepadBinding.shortcut(shortcut));

        return this;
    }
}

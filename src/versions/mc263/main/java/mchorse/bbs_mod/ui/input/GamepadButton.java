package mchorse.bbs_mod.ui.input;

/**
 * The buttons of a gamepad, triggers included, with the id their settings have. The first 16 are in every one.
 */
public enum GamepadButton
{
    A("a"),
    B("b"),
    X("x"),
    Y("y"),
    LB("lb"),
    RB("rb"),
    LT("lt"),
    RT("rt"),
    L3("l3"),
    R3("r3"),
    DPAD_UP("dpad_up"),
    DPAD_DOWN("dpad_down"),
    DPAD_LEFT("dpad_left"),
    DPAD_RIGHT("dpad_right"),
    VIEW("view"),
    MENU("menu"),
    /** Paddles in the back: the right ones and the left ones, each from the top. */
    P1("p1", true),
    P2("p2", true),
    P3("p3", true),
    P4("p4", true),
    /** The one to share, to capture or to mute, depending on the gamepad. */
    MISC("misc", true),
    TOUCHPAD("touchpad", true);

    public final String id;
    /** Whether only some gamepads have it. */
    public final boolean extra;

    GamepadButton(String id)
    {
        this(id, false);
    }

    GamepadButton(String id, boolean extra)
    {
        this.id = id;
        this.extra = extra;
    }
}

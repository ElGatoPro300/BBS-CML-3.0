package mchorse.bbs_mod.ui.input;

/**
 * The 16 buttons of a standard gamepad, triggers included, with the id their settings have.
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
    MENU("menu");

    public final String id;

    GamepadButton(String id)
    {
        this.id = id;
    }
}

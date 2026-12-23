package mchorse.bbs_mod.ui.input;

/**
 * Pure domain list of all 16 standard Xbox / GLFW gamepad digital & trigger inputs
 * with their persisted setting ids and default UI actions.
 */
public enum GamepadButton
{
    A("a", GamepadAction.LEFT_CLICK),
    B("b", GamepadAction.ESCAPE),
    X("x", GamepadAction.RIGHT_CLICK),
    Y("y", GamepadAction.SPACE),
    LB("lb", GamepadAction.BACK),
    RB("rb", GamepadAction.FORWARD),
    LT("lt", GamepadAction.PRECISION),
    RT("rt", GamepadAction.LEFT_CLICK),
    L3("l3", GamepadAction.MIDDLE_CLICK),
    R3("r3", GamepadAction.ENTER),
    DPAD_UP("dpad_up", GamepadAction.ARROW_UP),
    DPAD_DOWN("dpad_down", GamepadAction.ARROW_DOWN),
    DPAD_LEFT("dpad_left", GamepadAction.BACK),
    DPAD_RIGHT("dpad_right", GamepadAction.FORWARD),
    VIEW("view", GamepadAction.DELETE),
    MENU("menu", GamepadAction.ESCAPE);

    public final String id;
    public final GamepadAction defaultAction;

    GamepadButton(String id, GamepadAction defaultAction)
    {
        this.id = id;
        this.defaultAction = defaultAction;
    }
}

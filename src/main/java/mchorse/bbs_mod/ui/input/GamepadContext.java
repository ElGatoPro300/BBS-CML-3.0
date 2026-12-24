package mchorse.bbs_mod.ui.input;

/**
 * What the user is doing, which decides what the buttons of the gamepad do.
 */
public enum GamepadContext
{
    INTERFACE("gamepad"),
    TIMELINE("gamepad_timeline"),
    FLIGHT("gamepad_flight"),
    ACTOR("gamepad_actor");

    /** Id of the settings category that holds the bindings. */
    public final String category;

    GamepadContext(String category)
    {
        this.category = category;
    }
}

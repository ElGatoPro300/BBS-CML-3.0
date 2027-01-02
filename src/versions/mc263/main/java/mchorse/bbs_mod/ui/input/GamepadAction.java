package mchorse.bbs_mod.ui.input;

/**
 * Pure domain catalog of UI actions assignable to any gamepad button or trigger.
 * The id is what gets saved. The first saved files had the ordinal instead, so the order of the
 * entries stays as it is and new ones go at the end.
 */
public enum GamepadAction
{
    NONE("none"),
    LEFT_CLICK("left_click"),
    RIGHT_CLICK("right_click"),
    MIDDLE_CLICK("middle_click"),
    ESCAPE("escape"),
    SPACE("space"),
    ENTER("enter"),
    BACK("back"),
    FORWARD("forward"),
    ARROW_UP("arrow_up"),
    ARROW_DOWN("arrow_down"),
    DELETE("delete"),
    PRECISION("precision"),
    /** The same as without the modifier, or as in the interface when the context doesn't say anything. */
    INHERIT("inherit"),
    /** Gives the other buttons their second binding while it is held. */
    MODIFIER("modifier"),
    HOLD_SHIFT("hold_shift"),
    HOLD_CONTROL("hold_control"),
    HOLD_ALT("hold_alt"),
    SCROLL_UP("scroll_up"),
    SCROLL_DOWN("scroll_down"),
    /** Makes the sticks fly the camera while it is held, in the panels where the camera is free. */
    FLY_CAMERA("fly_camera"),
    FLY_UP("fly_up"),
    FLY_DOWN("fly_down"),
    SPRINT("sprint"),
    SLOT_PREVIOUS("slot_previous"),
    SLOT_NEXT("slot_next"),
    /** Goes through what the sticks fill in the controlled actor: its look, the sticks, the triggers or the extras. */
    STICK_MODE("stick_mode"),
    /** Goes to the next control in that direction. */
    NAVIGATE_UP("navigate_up", 0, -1),
    NAVIGATE_DOWN("navigate_down", 0, 1),
    NAVIGATE_LEFT("navigate_left", -1, 0),
    NAVIGATE_RIGHT("navigate_right", 1, 0),
    /** Opens the ring of actions while it is held. */
    RADIAL_MENU("radial_menu"),
    /** Keeps the gyroscope from looking while it is held, to bring the hands back without turning. */
    STOP_GYRO("stop_gyro");

    public final String id;
    /** Direction of the control to go to, zeros for the actions that don't go anywhere. */
    public final int navigateX;
    public final int navigateY;

    GamepadAction(String id)
    {
        this(id, 0, 0);
    }

    GamepadAction(String id, int navigateX, int navigateY)
    {
        this.id = id;
        this.navigateX = navigateX;
        this.navigateY = navigateY;
    }

    /** @return the action with that id, or {@code null} if there is none */
    public static GamepadAction byId(String id)
    {
        for (GamepadAction action : values())
        {
            if (action.id.equals(id))
            {
                return action;
            }
        }

        return null;
    }

    public static GamepadAction byOrdinal(int index)
    {
        GamepadAction[] values = values();

        return index >= 0 && index < values.length ? values[index] : NONE;
    }

    public boolean isNavigation()
    {
        return this.navigateX != 0 || this.navigateY != 0;
    }
}

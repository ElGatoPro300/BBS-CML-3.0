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
    SCROLL_DOWN("scroll_down");

    public final String id;

    GamepadAction(String id)
    {
        this.id = id;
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
}

package mchorse.bbs_mod.ui.input;

/**
 * Pure domain catalog of UI actions assignable to any gamepad button or trigger.
 * Ordinal order is persisted in {@code keybinds.json}; append new entries at the end only.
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
    PRECISION("precision");

    public final String id;

    GamepadAction(String id)
    {
        this.id = id;
    }

    public static GamepadAction byOrdinal(int index)
    {
        GamepadAction[] values = values();

        return index >= 0 && index < values.length ? values[index] : NONE;
    }
}

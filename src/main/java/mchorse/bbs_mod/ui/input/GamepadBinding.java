package mchorse.bbs_mod.ui.input;

/**
 * What a gamepad button does: an action of its own, or any of the keyboard shortcuts of the editor.
 *
 * @param shortcut category and id of the shortcut ({@code camera/flight}), or {@code null} for an action
 */
public record GamepadBinding(GamepadAction action, String shortcut)
{
    public static final GamepadBinding NONE = of(GamepadAction.NONE);
    public static final GamepadBinding INHERIT = of(GamepadAction.INHERIT);

    private static final String SHORTCUT_PREFIX = "key:";

    public static GamepadBinding of(GamepadAction action)
    {
        return new GamepadBinding(action, null);
    }

    public static GamepadBinding shortcut(String shortcut)
    {
        return new GamepadBinding(GamepadAction.NONE, shortcut);
    }

    /** @return the binding saved as that text, or {@code null} if it doesn't say anything known */
    public static GamepadBinding parse(String text)
    {
        if (text.startsWith(SHORTCUT_PREFIX))
        {
            return shortcut(text.substring(SHORTCUT_PREFIX.length()));
        }

        GamepadAction action = GamepadAction.byId(text);

        return action == null ? null : of(action);
    }

    public boolean is(GamepadAction action)
    {
        return this.shortcut == null && this.action == action;
    }

    @Override
    public String toString()
    {
        return this.shortcut == null ? this.action.id : SHORTCUT_PREFIX + this.shortcut;
    }
}

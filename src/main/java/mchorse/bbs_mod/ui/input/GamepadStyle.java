package mchorse.bbs_mod.ui.input;

import java.util.Locale;

/**
 * What is printed on the buttons of a gamepad. The buttons are told apart by their place, so the
 * one at the bottom is {@link GamepadButton#A} whatever it says.
 */
public enum GamepadStyle
{
    AUTO, XBOX, PLAYSTATION, SWITCH;

    /** USB vendors as they come in the GUID of SDL, low byte first. */
    private static final String VENDOR_SONY = "4c05";
    private static final String VENDOR_NINTENDO = "7e05";
    private static final int VENDOR_START = 8;

    /** @return the style of a gamepad by its name and GUID, never {@link #AUTO} */
    public static GamepadStyle detect(String name, String guid)
    {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);

        if (guid != null && guid.startsWith(VENDOR_SONY, VENDOR_START) || lower.matches(".*(ps[345]|playstation|dualshock|dualsense).*"))
        {
            return PLAYSTATION;
        }

        if (guid != null && guid.startsWith(VENDOR_NINTENDO, VENDOR_START) || lower.matches(".*(nintendo|switch|joy-con).*"))
        {
            return SWITCH;
        }

        return XBOX;
    }

    /** @return what the button says */
    public String getGlyph(GamepadButton button)
    {
        return switch (button)
        {
            case A -> this.pick("A", "✕", "B");
            case B -> this.pick("B", "○", "A");
            case X -> this.pick("X", "□", "Y");
            case Y -> this.pick("Y", "△", "X");
            case LB -> this.pick("LB", "L1", "L");
            case RB -> this.pick("RB", "R1", "R");
            case LT -> this.pick("LT", "L2", "ZL");
            case RT -> this.pick("RT", "R2", "ZR");
            case L3 -> this.pick("LS", "L3", "LS");
            case R3 -> this.pick("RS", "R3", "RS");
            case DPAD_UP -> "↑";
            case DPAD_DOWN -> "↓";
            case DPAD_LEFT -> "←";
            case DPAD_RIGHT -> "→";
            case VIEW -> this.pick("View", "Create", "−");
            case MENU -> this.pick("Menu", "Options", "+");
        };
    }

    private String pick(String xbox, String playStation, String nintendo)
    {
        return switch (this)
        {
            case PLAYSTATION -> playStation;
            case SWITCH -> nintendo;
            default -> xbox;
        };
    }
}

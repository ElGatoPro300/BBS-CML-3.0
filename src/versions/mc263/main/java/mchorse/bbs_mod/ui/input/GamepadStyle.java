package mchorse.bbs_mod.ui.input;

/**
 * What is printed on the buttons of a gamepad. The buttons are told apart by their place, so the
 * one at the bottom is {@link GamepadButton#A} whatever it says.
 */
public enum GamepadStyle
{
    AUTO, XBOX, PLAYSTATION, SWITCH;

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
            case P1 -> "P1";
            case P2 -> "P2";
            case P3 -> "P3";
            case P4 -> "P4";
            case MISC -> this.pick("Share", "Mute", "Capture");
            case TOUCHPAD -> "Touchpad";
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

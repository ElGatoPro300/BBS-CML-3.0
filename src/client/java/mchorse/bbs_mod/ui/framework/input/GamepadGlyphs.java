package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadStyle;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Draws the buttons the way they look in the gamepad.
 */
final class GamepadGlyphs
{
    static final int HEIGHT = 12;

    private static final int PADDING = 3;

    private GamepadGlyphs()
    {}

    static int getWidth(Batcher2D batcher, GamepadStyle style, GamepadButton button)
    {
        return Math.max(HEIGHT, batcher.getFont().getWidth(style.getGlyph(button)) + PADDING * 2);
    }

    static void render(Batcher2D batcher, GamepadStyle style, GamepadButton button, int x, int y)
    {
        String glyph = style.getGlyph(button);
        int w = getWidth(batcher, style, button);
        int textX = x + (w - batcher.getFont().getWidth(glyph)) / 2 + 1;

        /* No corners, which is as round as a box of this size gets */
        batcher.box(x + 1, y, x + w - 1, y + HEIGHT, 0xFF2A2A33);
        batcher.box(x, y + 1, x + w, y + HEIGHT - 1, 0xFF2A2A33);
        batcher.text(glyph, textX, y + (HEIGHT - batcher.getFont().getHeight()) / 2 + 1, getColor(style, button));
    }

    private static int getColor(GamepadStyle style, GamepadButton button)
    {
        if (style == GamepadStyle.SWITCH)
        {
            return Colors.WHITE;
        }

        boolean playStation = style == GamepadStyle.PLAYSTATION;

        return switch (button)
        {
            case A -> playStation ? 0xFF8FB4F0 : 0xFF7BC74D;
            case B -> playStation ? 0xFFF0706E : 0xFFE8564F;
            case X -> playStation ? 0xFFE59AD0 : 0xFF4FA3E8;
            case Y -> playStation ? 0xFF5FD0A8 : 0xFFF2C037;
            default -> Colors.WHITE;
        };
    }
}

package mchorse.bbs_mod.ui.framework.input;

import mchorse.bbs_mod.ui.framework.UIBaseMenu;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.input.GamepadAction;
import mchorse.bbs_mod.ui.input.GamepadBinding;
import mchorse.bbs_mod.ui.input.GamepadButton;
import mchorse.bbs_mod.ui.input.GamepadContext;
import mchorse.bbs_mod.ui.input.GamepadStyle;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Strip at the bottom of the menu that tells what the buttons do.
 */
final class GamepadHints
{
    private static final int ROW = GamepadGlyphs.HEIGHT + 4;
    private static final int MARGIN = 6;

    private GamepadHints()
    {}

    /** @param modifier whether to show only what changes with the modifier held */
    static void render(UIBaseMenu menu, GamepadStyle style, GamepadContext context, boolean modifier)
    {
        Batcher2D batcher = menu.context.batcher;
        int rows = layout(menu, style, context, modifier, 0, false);

        if (rows > 0)
        {
            int top = menu.height - rows * ROW - 2;

            batcher.box(0, top, menu.width, menu.height, Colors.A75);
            layout(menu, style, context, modifier, top + 2, true);
        }
    }

    /** @return how many rows it takes */
    private static int layout(UIBaseMenu menu, GamepadStyle style, GamepadContext context, boolean modifier, int y, boolean draw)
    {
        Batcher2D batcher = menu.context.batcher;
        int x = MARGIN;
        int rows = 0;

        for (GamepadButton button : GamepadButton.values())
        {
            GamepadBinding binding = GamepadSettings.getBinding(context, button, modifier);

            if (binding.is(GamepadAction.NONE) || modifier && binding.equals(GamepadSettings.getBinding(context, button, false)))
            {
                continue;
            }

            String label = GamepadBindings.getLabel(binding).get();
            int glyph = GamepadGlyphs.getWidth(batcher, style, button);
            int w = glyph + 3 + batcher.getFont().getWidth(label) + 10;

            if (rows == 0 || x + w > menu.width - MARGIN)
            {
                y += rows == 0 ? 0 : ROW;
                x = MARGIN;
                rows += 1;
            }

            if (draw)
            {
                GamepadGlyphs.render(batcher, style, button, x, y);
                batcher.text(label, x + glyph + 3, y + 2, Colors.LIGHTEST_GRAY);
            }

            x += w;
        }

        return rows;
    }
}

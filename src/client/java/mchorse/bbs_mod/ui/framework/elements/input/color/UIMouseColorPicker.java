package mchorse.bbs_mod.ui.framework.elements.input.color;

import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.IntConsumer;

/**
 * Opens the usual colour picker at the mouse, over the context menu layer; the receiver gets the RGB (no alpha) each time it changes.
 * Shared by the timelines that colour their rows (the variable groups, the modifier folders).
 */
public final class UIMouseColorPicker
{
    private static final int PICKER_WIDTH = 200;
    private static final int PICKER_HEIGHT = 85;

    private UIMouseColorPicker()
    {
    }

    public static void open(UIContext context, int rgb, IntConsumer apply)
    {
        UIColorPicker picker = new UIColorPicker((color) -> apply.accept(color & Colors.RGB));

        picker.wh(PICKER_WIDTH, PICKER_HEIGHT);
        picker.setColor(Colors.A100 | rgb);
        context.menu.overlay.add(picker);
        picker.setup(context.globalX(context.mouseX), context.globalY(context.mouseY));
        picker.bounds(context.menu.main, 2);
        picker.resize();
    }
}

package mchorse.bbs_mod.modifiers.ui.panel;

import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.utils.colors.Colors;

/**
 * Marks the X, Y and Z trackpads of a modifier inspector with the colour of their axis (red, green, blue), so every
 * triple of a modifier reads the same way as the transform rows. Tooltips are left to the caller: most fields have
 * their own description.
 */
public final class ModifierAxisFields
{
    private static final int[] AXES = {Colors.RED, Colors.GREEN, Colors.BLUE};

    private ModifierAxisFields()
    {}

    /** The colour of an axis, by index (0 is X); indices beyond Z repeat the cycle. */
    public static int color(int axis)
    {
        return AXES[Math.floorMod(axis, AXES.length)];
    }

    /** Colours one trackpad as the given axis (0 is X). */
    public static UITrackpad tint(UITrackpad trackpad, int axis)
    {
        trackpad.textbox.setColor(color(axis));

        return trackpad;
    }

    /** Colours a triple of trackpads as X, Y and Z. */
    public static void tint(UITrackpad x, UITrackpad y, UITrackpad z)
    {
        tint(x, 0);
        tint(y, 1);
        tint(z, 2);
    }
}

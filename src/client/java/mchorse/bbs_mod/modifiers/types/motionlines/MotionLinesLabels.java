package mchorse.bbs_mod.modifiers.types.motionlines;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of what only a Motion Lines has, the ones of the panel and of the tracks. */
final class MotionLinesLabels
{
    private static final String MODIFIERS = "bbs.ui.forms.editors.modifiers.";
    private static final String PREFIX = MODIFIERS + "motion_lines.";
    private static final String EFFECTS = "bbs.ui.camera.panels.effects.";

    private MotionLinesLabels()
    {}

    static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }

    static IKey shape()
    {
        return L10n.lang(EFFECTS + "subgroup.shape");
    }

    static IKey colors()
    {
        return L10n.lang(EFFECTS + "subgroup.colors");
    }

    /** The name of a keyed parameter, or {@code null} for one that is not of the lines. */
    static IKey param(String id)
    {
        return switch (id)
        {
            case "count" -> L10n.lang(MODIFIERS + "var.count");
            case "length" -> L10n.lang(MODIFIERS + "array.length");
            case "max_length" -> L10n.lang(MODIFIERS + "smear.max_length");
            case "seed" -> L10n.lang(EFFECTS + "seed");
            case "width" -> L10n.lang(MODIFIERS + "transition_texture.wave_width");
            case "length_random", "taper", "spread_x", "spread_y", "spread_z", "gap",
                "start_color_r", "start_color_g", "start_color_b", "start_color_a", "end_color_r", "end_color_g", "end_color_b", "end_color_a" -> own(id);
            default -> null;
        };
    }

    /** The name of a group of tracks, or {@code null} for one that is not of the lines. */
    static IKey group(String id)
    {
        return switch (id)
        {
            case "shape" -> shape();
            case "start_color", "end_color" -> own(id);
            default -> null;
        };
    }
}

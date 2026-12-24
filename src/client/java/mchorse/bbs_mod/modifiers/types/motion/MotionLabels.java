package mchorse.bbs_mod.modifiers.types.motion;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of what the modifiers that follow the motion share, the ones of the panel and of the tracks. */
public final class MotionLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.motion.";

    private MotionLabels()
    {}

    public static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    public static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }

    static IKey direction()
    {
        return L10n.lang("bbs.ui.snowstorm.shape.direction");
    }

    /** The name of a keyed parameter, or {@code null} for one that is not shared. */
    public static IKey param(String id)
    {
        return switch (id)
        {
            case "window", "min_speed", "speed_fade", "min_turn", "turn_fade", "manual_x", "manual_y", "manual_z" -> own(id);
            default -> null;
        };
    }

    /** The name of a group of tracks, or {@code null} for one that is not shared. */
    public static IKey group(String id)
    {
        return switch (id)
        {
            case "tolerance" -> own("tolerance");
            case "direction" -> direction();
            default -> null;
        };
    }
}

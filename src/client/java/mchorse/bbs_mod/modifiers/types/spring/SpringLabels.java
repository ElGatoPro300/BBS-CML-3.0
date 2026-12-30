package mchorse.bbs_mod.modifiers.types.spring;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.types.motion.MotionLabels;
import mchorse.bbs_mod.ui.UIKeys;

/** The names of what a Spring has. */
final class SpringLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.spring.";

    private SpringLabels()
    {}

    static IKey own(String id)
    {
        return switch (id)
        {
            case "speed" -> UIKeys.FORMS_EDITORS_MODIFIERS_SPEED;
            case "separate_bones" -> MotionLabels.own(id);
            case "position" -> L10n.lang("bbs.ui.keyframes.track_group.position");
            case "turn" -> L10n.lang("bbs.ui.keyframes.track_group.rotation");
            default -> L10n.lang(PREFIX + id);
        };
    }

    static IKey tip(String id)
    {
        return id.equals("separate_bones") ? MotionLabels.tip(id) : L10n.lang(PREFIX + "tip." + id);
    }
}

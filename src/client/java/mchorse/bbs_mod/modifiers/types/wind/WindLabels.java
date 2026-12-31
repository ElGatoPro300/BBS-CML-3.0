package mchorse.bbs_mod.modifiers.types.wind;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;

/** The names of what a Wind has. */
final class WindLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.wind.";
    private static final String PHYSICS = "bbs.ui.forms.editors.model.physics.wind_";

    private WindLabels()
    {}

    static IKey own(String id)
    {
        return switch (id)
        {
            case "speed" -> UIKeys.FORMS_EDITORS_MODIFIERS_SPEED;
            case "strength", "direction" -> L10n.lang(PHYSICS + id);
            default -> L10n.lang(PREFIX + id);
        };
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }
}

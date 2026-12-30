package mchorse.bbs_mod.modifiers.types.bevel;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of what a Bevel has. */
final class BevelLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.bevel.";

    private BevelLabels()
    {}

    static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }
}

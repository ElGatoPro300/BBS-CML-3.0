package mchorse.bbs_mod.modifiers.types.smear;

import mchorse.bbs_mod.l10n.L10n;
import mchorse.bbs_mod.l10n.keys.IKey;

/** The names of what only a Smear Frames has. */
final class SmearLabels
{
    private static final String PREFIX = "bbs.ui.forms.editors.modifiers.smear.";

    private SmearLabels()
    {}

    static IKey own(String id)
    {
        return L10n.lang(PREFIX + id);
    }

    static IKey seed()
    {
        return L10n.lang("bbs.ui.camera.panels.effects.seed");
    }

    static IKey blockSize()
    {
        return L10n.lang("bbs.ui.forms.editors.modifiers.transition_texture.block_size");
    }

    static IKey tip(String id)
    {
        return L10n.lang(PREFIX + "tip." + id);
    }
}

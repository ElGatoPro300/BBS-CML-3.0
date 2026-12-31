package mchorse.bbs_mod.modifiers.ui.stack;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** What the stack panel of a form shows: one family of its stack, or both, one under the other. */
public enum ModifierView
{
    ALL(null, Icons.LIST, UIKeys.MODIFIER_CATEGORY_ALL),
    MODIFIERS(ModifierFamily.MODIFIER, ModifierFamilyUi.icon(ModifierFamily.MODIFIER), ModifierFamilyUi.title(ModifierFamily.MODIFIER)),
    CONSTRAINTS(ModifierFamily.CONSTRAINT, ModifierFamilyUi.icon(ModifierFamily.CONSTRAINT), ModifierFamilyUi.title(ModifierFamily.CONSTRAINT));

    /** The only family it shows, or {@code null} for both. */
    public final ModifierFamily family;
    public final Icon icon;
    public final IKey label;

    private ModifierView(ModifierFamily family, Icon icon, IKey label)
    {
        this.family = family;
        this.icon = icon;
        this.label = label;
    }

    public boolean shows(ModifierFamily family)
    {
        return this.family == null || this.family == family;
    }

    public static ModifierView of(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? CONSTRAINTS : MODIFIERS;
    }
}

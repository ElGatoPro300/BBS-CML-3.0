package mchorse.bbs_mod.modifiers.ui;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/** The icon and the texts of each family of a stack, for the form editor and the timelines. */
public final class ModifierFamilyUi
{
    private ModifierFamilyUi()
    {}

    public static Icon icon(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? Icons.LOCKED : Icons.WRENCH;
    }

    public static IKey title(ModifierFamily family)
    {
        return pick(family, UIKeys.FORMS_EDITORS_MODIFIERS_TITLE, UIKeys.FORMS_EDITORS_MODEL_CONSTRAINTS_TITLE);
    }

    public static IKey add(ModifierFamily family)
    {
        return pick(family, UIKeys.FORMS_EDITORS_MODIFIERS_ADD, UIKeys.FORMS_EDITORS_CONSTRAINTS_ADD);
    }

    /** What the list of a form says while it is empty. */
    public static IKey emptyForm(ModifierFamily family)
    {
        return pick(family, UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY, UIKeys.FORMS_EDITORS_CONSTRAINTS_EMPTY);
    }

    /** What a timeline says while it is empty. */
    public static IKey emptyTimeline(ModifierFamily family)
    {
        return pick(family, UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY, UIKeys.FILM_WORKSPACE_CONSTRAINTS_EMPTY);
    }

    /** What a category of the menu to add says while it has no types. */
    public static IKey emptyCategory(ModifierFamily family)
    {
        return pick(family, UIKeys.FORMS_EDITORS_MODIFIERS_EMPTY_CATEGORY, UIKeys.FORMS_EDITORS_CONSTRAINTS_EMPTY_CATEGORY);
    }

    public static IKey reorderHint(ModifierFamily family)
    {
        return pick(family, UIKeys.FORMS_EDITORS_MODIFIERS_REORDER_HINT, UIKeys.FORMS_EDITORS_CONSTRAINTS_REORDER_HINT);
    }

    private static IKey pick(ModifierFamily family, IKey modifiers, IKey constraints)
    {
        return family == ModifierFamily.CONSTRAINT ? constraints : modifiers;
    }
}

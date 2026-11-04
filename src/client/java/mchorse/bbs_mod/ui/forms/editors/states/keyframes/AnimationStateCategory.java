package mchorse.bbs_mod.ui.forms.editors.states.keyframes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Track-view categories for the animation state editor (parity with film replay tabs).
 */
public enum AnimationStateCategory
{
    BASE(
        Icons.GEAR,
        UIKeys.FORMS_EDITOR_STATES_CATEGORY_BASE,
        UIKeys.FORMS_EDITOR_STATES_CATEGORY_BASE_TOOLTIP
    ),
    MODIFIERS(
        Icons.WRENCH,
        UIKeys.FORMS_EDITOR_STATES_CATEGORY_MODIFIERS,
        UIKeys.FORMS_EDITOR_STATES_CATEGORY_MODIFIERS_TOOLTIP
    ),
    VARIABLES(
        Icons.CURVES,
        UIKeys.FILM_WORKSPACE_VARIABLES,
        UIKeys.FORMS_EDITOR_STATES_CATEGORY_VARIABLES_TOOLTIP
    );

    public final Icon icon;
    public final IKey label;
    public final IKey tooltip;

    private AnimationStateCategory(Icon icon, IKey label, IKey tooltip)
    {
        this.icon = icon;
        this.label = label;
        this.tooltip = tooltip;
    }
}

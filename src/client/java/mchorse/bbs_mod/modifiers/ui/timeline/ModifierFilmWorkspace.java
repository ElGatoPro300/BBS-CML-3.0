package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ModifiersFeatures;
import mchorse.bbs_mod.modifiers.model.ModifierFamily;
import mchorse.bbs_mod.modifiers.ui.ModifierFamilyUi;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Categories of the Modifiers timeline of a film: the modifiers and the constraints of the selected replay, which share its stack, and the
 * modifiers of the clips, which have one of their own.
 */
public enum ModifierFilmWorkspace
{
    MODIFIERS(ModifierFamily.MODIFIER, ModifierFamilyUi.icon(ModifierFamily.MODIFIER), UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_REPLAY_TOOLTIP),
    CONSTRAINTS(ModifierFamily.CONSTRAINT, ModifierFamilyUi.icon(ModifierFamily.CONSTRAINT), UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_CONSTRAINTS_TOOLTIP),
    CLIP(ModifierFamily.MODIFIER, Icons.CAMERA, UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_CLIP_TOOLTIP);

    public final ModifierFamily family;
    public final Icon icon;
    public final IKey tooltip;

    private ModifierFilmWorkspace(ModifierFamily family, Icon icon, IKey tooltip)
    {
        this.family = family;
        this.icon = icon;
        this.tooltip = tooltip;
    }

    public boolean isEnabled()
    {
        return ModifiersFeatures.isEnabled(this.family);
    }

    /** The category of a replay that shows a family. */
    public static ModifierFilmWorkspace of(ModifierFamily family)
    {
        return family == ModifierFamily.CONSTRAINT ? CONSTRAINTS : MODIFIERS;
    }
}

package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.utils.icons.Icon;
import mchorse.bbs_mod.ui.utils.icons.Icons;

/**
 * Film Modifiers timeline workspace categories (Replay stack vs Film clip stack).
 */
public enum ModifierFilmWorkspace
{
    REPLAY(
        Icons.FILM,
        UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_REPLAY,
        UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_REPLAY_TOOLTIP
    ),
    CLIP(
        Icons.CAMERA,
        UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_CLIP,
        UIKeys.FILM_WORKSPACE_MODIFIERS_CATEGORY_CLIP_TOOLTIP
    );

    public final Icon icon;
    public final IKey label;
    public final IKey tooltip;

    private ModifierFilmWorkspace(Icon icon, IKey label, IKey tooltip)
    {
        this.icon = icon;
        this.label = label;
        this.tooltip = tooltip;
    }
}

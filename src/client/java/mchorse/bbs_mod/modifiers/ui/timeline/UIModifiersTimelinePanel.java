package mchorse.bbs_mod.modifiers.ui.timeline;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Film Modifiers timeline shell (phase 3c). Track mirror and keyframe lanes land
 * in later 3d–3f slices; this panel only mounts in the dock when the feature gate
 * is on.
 */
public class UIModifiersTimelinePanel extends UIElement
{
    public final UILabel emptyHint;

    private final UIFilmPanel film;

    public UIModifiersTimelinePanel(UIFilmPanel film)
    {
        this.film = film;
        this.emptyHint = UI.label(UIKeys.FILM_WORKSPACE_MODIFIERS_EMPTY).background();

        this.column(4).vertical().stretch();
        this.add(this.emptyHint);
    }

    public UIFilmPanel getFilm()
    {
        return this.film;
    }
}

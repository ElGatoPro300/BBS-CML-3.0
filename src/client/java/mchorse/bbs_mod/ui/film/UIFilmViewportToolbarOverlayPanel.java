package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIToolbarOrderOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;

/** Order and visibility of the buttons of the viewport strip. */
class UIFilmViewportToolbarOverlayPanel extends UIToolbarOrderOverlayPanel
{
    UIFilmViewportToolbarOverlayPanel()
    {
        super(
            UIKeys.FILM_VIEWPORT_TOOLBAR_TITLE,
            UIKeys.FILM_PREVIEW_VIEWPORT_TOOLBAR_HINT,
            BBSSettings.editorViewportToolbar,
            ViewportToolbarButtons::getIcon,
            ViewportToolbarButtons::getTooltip,
            null
        );
    }
}

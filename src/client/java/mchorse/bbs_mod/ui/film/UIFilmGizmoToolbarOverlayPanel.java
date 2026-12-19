package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIToolbarOrderOverlayPanel;
import mchorse.bbs_mod.ui.UIKeys;

/**
 * Customize film viewport gizmo toolbar order/visibility — mirrors form G5 overlay.
 */
public class UIFilmGizmoToolbarOverlayPanel extends UIToolbarOrderOverlayPanel
{
    public UIFilmGizmoToolbarOverlayPanel(Runnable onChange)
    {
        super(
            UIKeys.FILM_GIZMO_TOOLBAR_TITLE,
            UIKeys.FILM_PREVIEW_GIZMO_TOOLBAR_HINT,
            BBSSettings.editorGizmoToolbar,
            GizmoToolbarButtons::getIcon,
            GizmoToolbarButtons::getTooltip,
            onChange
        );
    }
}

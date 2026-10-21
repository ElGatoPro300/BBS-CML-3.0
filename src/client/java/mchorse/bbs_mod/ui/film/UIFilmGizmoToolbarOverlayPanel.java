package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIIconToolbarOrderEditor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;

/**
 * Customize film viewport gizmo toolbar order/visibility — mirrors form G5 overlay.
 */
public class UIFilmGizmoToolbarOverlayPanel extends UIOverlayPanel
{
    public UIFilmGizmoToolbarOverlayPanel(Runnable onChange)
    {
        super(UIKeys.FILM_GIZMO_TOOLBAR_TITLE);

        this.resizable(300, 220);

        UIIconToolbarOrderEditor editor = new UIIconToolbarOrderEditor(
            BBSSettings.editorGizmoToolbar,
            GizmoToolbarButtons::getIcon,
            GizmoToolbarButtons::getTooltip,
            onChange
        );

        editor.w(1F);

        UILabel hint = UI.label(UIKeys.FILM_PREVIEW_GIZMO_TOOLBAR_HINT, 0).color(0x888888);

        hint.relative(editor).w(1F);

        UIElement column = UI.column(4, hint.marginBottom(4), editor);

        column.relative(this.content).w(1F).h(1F);
        this.content.add(column);
    }
}

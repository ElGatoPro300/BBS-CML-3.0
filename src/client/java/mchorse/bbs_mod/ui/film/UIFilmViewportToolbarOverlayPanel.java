package mchorse.bbs_mod.ui.film;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.settings.ui.UIIconToolbarOrderEditor;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;
import mchorse.bbs_mod.ui.utils.UI;
import mchorse.bbs_mod.utils.colors.Colors;

/** Order and visibility of the buttons of the viewport strip. */
class UIFilmViewportToolbarOverlayPanel extends UIOverlayPanel
{
    UIFilmViewportToolbarOverlayPanel()
    {
        super(UIKeys.FILM_VIEWPORT_TOOLBAR_TITLE);

        this.resizable(300, 220);

        UIIconToolbarOrderEditor editor = new UIIconToolbarOrderEditor(
            BBSSettings.editorViewportToolbar,
            ViewportToolbarButtons::getIcon,
            ViewportToolbarButtons::getTooltip,
            null
        );

        editor.w(1F);

        UILabel hint = UI.label(UIKeys.FILM_PREVIEW_VIEWPORT_TOOLBAR_HINT, 0).color(Colors.GRAY);

        hint.relative(editor).w(1F);

        UIElement column = UI.column(4, hint.marginBottom(4), editor);

        column.relative(this.content).w(1F).h(1F);
        this.content.add(column);
    }
}

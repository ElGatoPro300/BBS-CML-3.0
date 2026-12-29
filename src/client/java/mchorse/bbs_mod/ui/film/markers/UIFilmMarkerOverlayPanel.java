package mchorse.bbs_mod.ui.film.markers;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.input.UIColor;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIPromptOverlayPanel;
import mchorse.bbs_mod.utils.colors.Colors;

/** Asks for the name and the color of a marker. The name can be left empty. */
final class UIFilmMarkerOverlayPanel extends UIPromptOverlayPanel
{
    private int color;

    UIFilmMarkerOverlayPanel(IKey title, String name, int color, Result result)
    {
        super(title, UIKeys.FILM_MARKERS_NAME);

        this.color = color;
        this.callback = (text) -> result.accept(text.trim(), this.color);
        this.text.setText(name);

        UIColor picker = new UIColor((picked) -> this.color = picked & Colors.RGB);

        picker.noLabel().w(20);
        picker.setColor(color);
        this.bar.prepend(picker);
    }

    interface Result
    {
        void accept(String name, int color);
    }
}

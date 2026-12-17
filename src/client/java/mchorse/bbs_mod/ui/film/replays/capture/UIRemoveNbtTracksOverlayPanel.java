package mchorse.bbs_mod.ui.film.replays.capture;

import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIConfirmOverlayPanel;

import java.util.function.Consumer;

/**
 * Asks before removing NBT tracks, with the choice to add their keys to the excluded list of the replay, so the capture
 * does not bring them back. The callback gets that choice, only when the removal is confirmed.
 */
public class UIRemoveNbtTracksOverlayPanel extends UIConfirmOverlayPanel
{
    private final UIToggle exclude;

    public UIRemoveNbtTracksOverlayPanel(int count, Consumer<Boolean> remove)
    {
        super(UIKeys.FILM_MOB_CAPTURE_REMOVE_KEY, UIKeys.FILM_MOB_CAPTURE_REMOVE_KEY_MESSAGE.format(count), null);

        this.exclude = new UIToggle(UIKeys.FILM_MOB_CAPTURE_REMOVE_KEY_EXCLUDE, false, null);
        this.exclude.relative(this.content).x(10).y(1F, -48).w(1F, -20).h(14);
        this.content.add(this.exclude);
        this.callback = (confirmed) ->
        {
            if (confirmed)
            {
                remove.accept(this.exclude.getValue());
            }
        };
    }
}

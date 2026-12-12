package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;

/**
 * A mode of a timeline that waits for the user to point where an action goes: it shows what a click would do, a left
 * click does it, and Escape or a right click drops it.
 */
public interface TimelineInteraction
{
    /** What the user is asked to do. */
    public IKey getHint();

    /** Draws what a click at the pointer would do. */
    public void renderPreview(UIContext context);

    /** A left click on the timeline. True when it did the action, which ends the mode. */
    public boolean confirm(UIContext context);

    /** A key while the mode is on (Escape is the controller's: it drops the mode). True when the mode took it. */
    public default boolean keyPressed(UIContext context)
    {
        return false;
    }
}

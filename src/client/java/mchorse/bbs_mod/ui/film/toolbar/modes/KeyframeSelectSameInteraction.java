package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;

/**
 * Picks a keyframe and selects every one holding its value, on all tracks or only on its own. A click away from any
 * keyframe gives up.
 */
class KeyframeSelectSameInteraction extends KeyframeInteraction
{
    private final boolean trackOnly;

    KeyframeSelectSameInteraction(UIKeyframes keyframes, IKey hint, boolean trackOnly)
    {
        super(keyframes, hint, null);

        this.trackOnly = trackOnly;
    }

    @Override
    public void renderPreview(UIContext context)
    {}

    @Override
    public boolean confirm(UIContext context)
    {
        this.actions.selectSame(context.mouseX, context.mouseY, this.trackOnly, Window.isShiftPressed());

        return true;
    }
}

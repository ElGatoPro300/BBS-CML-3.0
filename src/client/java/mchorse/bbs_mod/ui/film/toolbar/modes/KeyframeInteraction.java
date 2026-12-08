package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.KeyframeActions;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;

/** A mode of a keyframe timeline. Its tick is the one of the pointer, or a fixed one so only the track is picked. */
abstract class KeyframeInteraction implements TimelineInteraction
{
    protected final UIKeyframes keyframes;
    protected final KeyframeActions actions;
    private final IKey hint;
    private final Float tick;

    KeyframeInteraction(UIKeyframes keyframes, IKey hint, Float tick)
    {
        this.keyframes = keyframes;
        this.actions = keyframes.getActions();
        this.hint = hint;
        this.tick = tick;
    }

    @Override
    public IKey getHint()
    {
        return this.hint;
    }

    /** The pointer snaps to whole ticks unless Shift is held, like Ctrl and Alt clicks do. */
    protected float getTick(UIContext context)
    {
        if (this.tick != null)
        {
            return this.tick;
        }

        float pointer = (float) this.keyframes.fromGraphX(context.mouseX);

        return Window.isShiftPressed() ? pointer : Math.round(pointer);
    }
}

package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.List;
import java.util.Map;

/**
 * Places a copy of some keyframes: the clipboard to paste, the selection to duplicate. Keyframes of a single track go to
 * the track under the pointer, if it holds the same kind of value; several tracks go back to their own.
 */
class KeyframePlacementInteraction extends KeyframeInteraction
{
    private final Map<String, UIKeyframes.PastedKeyframes> copy;

    KeyframePlacementInteraction(UIKeyframes keyframes, IKey hint, Map<String, UIKeyframes.PastedKeyframes> copy, Float tick)
    {
        super(keyframes, hint, tick);

        this.copy = copy;
    }

    @Override
    public void renderPreview(UIContext context)
    {
        for (Pair<UIKeyframeSheet, Float> target : this.getTargets(context))
        {
            this.actions.renderPreview(context, target.a, target.b, Colors.YELLOW);
        }
    }

    @Override
    public boolean confirm(UIContext context)
    {
        if (this.getTargets(context).isEmpty())
        {
            return false;
        }

        this.actions.place(this.copy, this.getTick(context), context.mouseY);

        return true;
    }

    private List<Pair<UIKeyframeSheet, Float>> getTargets(UIContext context)
    {
        return this.actions.getPlacement(this.copy, this.getTick(context), context.mouseY);
    }
}

package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;

import java.util.function.Consumer;
import java.util.function.Predicate;

/** Asks for a track, among the ones that fit, which pulse until one is clicked. */
class TrackPickInteraction implements TimelineInteraction
{
    private final UIKeyframes keyframes;
    private final IKey hint;
    private final Predicate<UIKeyframeSheet> eligible;
    private final Consumer<UIKeyframeSheet> action;

    TrackPickInteraction(UIKeyframes keyframes, IKey hint, Predicate<UIKeyframeSheet> eligible, Consumer<UIKeyframeSheet> action)
    {
        this.keyframes = keyframes;
        this.hint = hint;
        this.eligible = eligible;
        this.action = action;
    }

    boolean isEligible(UIKeyframeSheet sheet)
    {
        return sheet != null && this.eligible.test(sheet);
    }

    @Override
    public IKey getHint()
    {
        return this.hint;
    }

    @Override
    public void renderPreview(UIContext context)
    {}

    @Override
    public boolean confirm(UIContext context)
    {
        UIKeyframeSheet sheet = this.keyframes.getActions().getSheetAt(context.mouseY);

        if (!this.isEligible(sheet))
        {
            return false;
        }

        this.action.accept(sheet);

        return true;
    }
}

package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.function.IntConsumer;

/** A pulsing line follows the pointer until a click puts the start or the end of the loop there. */
class LoopMarkerInteraction implements TimelineInteraction
{
    private final UIClips clips;
    private final IKey hint;
    private final IntConsumer action;

    LoopMarkerInteraction(UIClips clips, IKey hint, IntConsumer action)
    {
        this.clips = clips;
        this.hint = hint;
        this.action = action;
    }

    @Override
    public IKey getHint()
    {
        return this.hint;
    }

    @Override
    public void renderPreview(UIContext context)
    {
        int x = this.clips.toGraphX(this.getTick(context));

        context.batcher.box(x, this.clips.area.y, x + 1, this.clips.area.ey(), Colors.setA(Colors.WHITE, ModifierTrackPickVisuals.pulseAlpha(0F, 1F)));
    }

    @Override
    public boolean confirm(UIContext context)
    {
        this.action.accept(this.getTick(context));

        return true;
    }

    private int getTick(UIContext context)
    {
        return Math.max(0, this.clips.fromGraphX(context.mouseX));
    }
}

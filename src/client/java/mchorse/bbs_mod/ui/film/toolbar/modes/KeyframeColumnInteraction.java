package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframes;
import mchorse.bbs_mod.utils.colors.Colors;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;

import java.util.Collection;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Inserts keyframes on a set of tracks at once, at the tick of the pointer. */
class KeyframeColumnInteraction extends KeyframeInteraction
{
    private final Supplier<Collection<? extends KeyframeChannel<?>>> channels;
    private final Consumer<Float> insert;

    /**
     * @param channels the tracks the column writes, for the preview
     * @param insert writes them at a tick
     */
    KeyframeColumnInteraction(UIKeyframes keyframes, IKey hint, Supplier<Collection<? extends KeyframeChannel<?>>> channels, Consumer<Float> insert)
    {
        super(keyframes, hint, null);

        this.channels = channels;
        this.insert = insert;
    }

    @Override
    public void renderPreview(UIContext context)
    {
        Collection<? extends KeyframeChannel<?>> column = this.channels.get();
        float tick = this.getTick(context);

        for (UIKeyframeSheet sheet : this.keyframes.getGraph().getSheets())
        {
            /* By identity: channels compare equal when they hold the same keyframes, as empty ones do */
            if (column.stream().anyMatch((channel) -> channel == sheet.channel))
            {
                this.actions.renderPreview(context, sheet, tick, Colors.WHITE);
            }
        }
    }

    @Override
    public boolean confirm(UIContext context)
    {
        this.insert.accept(this.getTick(context));

        return true;
    }
}

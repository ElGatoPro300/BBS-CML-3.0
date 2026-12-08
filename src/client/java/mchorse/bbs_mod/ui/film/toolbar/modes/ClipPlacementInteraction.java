package mchorse.bbs_mod.ui.film.toolbar.modes;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.modifiers.ui.interaction.ModifierTrackPickVisuals;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.UIClips;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.colors.Colors;

import org.joml.Vector3i;

import java.util.function.Consumer;

/** A box of the length of a new clip follows the pointer over the layers, until a click says where it goes. */
class ClipPlacementInteraction implements TimelineInteraction
{
    private final UIClips clips;
    private final IKey hint;
    private final int duration;
    private final Integer tick;
    private final Consumer<Vector3i> action;

    /**
     * @param tick the tick of the clip, or null to follow the pointer
     * @param action gets tick, layer and duration, the latter shortened to fit before the next clip
     */
    ClipPlacementInteraction(UIClips clips, IKey hint, int duration, Integer tick, Consumer<Vector3i> action)
    {
        this.clips = clips;
        this.hint = hint;
        this.duration = duration;
        this.tick = tick;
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
        Vector3i place = this.getPlace(context);

        if (place == null)
        {
            return;
        }

        int x = this.clips.toGraphX(place.x);
        int ex = this.clips.toGraphX(place.x + place.z);
        int y = this.clips.toLayerY(place.y);
        int ey = y + this.clips.getLayerHeight();
        float alpha = ModifierTrackPickVisuals.pulseAlpha(0.1F, 1F);

        context.batcher.box(x, y, ex, ey, Colors.setA(Colors.WHITE, alpha * 0.2F));
        context.batcher.outline(x, y, ex, ey, Colors.setA(Colors.WHITE, alpha));
    }

    @Override
    public boolean confirm(UIContext context)
    {
        Vector3i place = this.getPlace(context);

        if (place == null)
        {
            context.notifyError(UIKeys.CAMERA_TIMELINE_CANT_FIT_NOTIFICATION);

            return false;
        }

        this.action.accept(place);

        return true;
    }

    private Vector3i getPlace(UIContext context)
    {
        int layer = this.clips.fromLayerY(context.mouseY);

        if (layer < 0)
        {
            return null;
        }

        int at = this.tick != null ? this.tick : Math.max(0, this.clips.fromGraphX(context.mouseX));

        return this.clips.getActions().fit(at, layer, this.duration);
    }
}

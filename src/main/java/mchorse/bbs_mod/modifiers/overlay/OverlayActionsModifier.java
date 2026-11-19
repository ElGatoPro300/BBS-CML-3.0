package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.forms.values.ValueActionsOverlay;
import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/**
 * A layer on the actions of a model form (the slots that map to animations): one keyed track whose keys say, per slot, which
 * fields are overridden (see {@link OverlayActionsTrack}). The keys live in the keyframe maps of the host; the value of the track
 * on the modifier is the default a new key starts from and, like every keyable parameter, what lets the column of the timeline (the
 * {@code enabled} parent key and this child key) be kept together by {@code ModifierKeyframeColumnSync}. The merge with the layers
 * below is {@code ActionOverlayMath}.
 */
public class OverlayActionsModifier extends Modifier
{
    /** The track of the actions: a child of the package row, as the parameters of the other modifiers are. */
    public final ValueActionsOverlay actions = new ValueActionsOverlay(OverlayActionsTrack.PARAM, new ActionsOverlay());

    public OverlayActionsModifier()
    {
        this.add(this.actions);
    }

    @Override
    public Link getType()
    {
        return OverlayActionsModifierType.ID;
    }
}

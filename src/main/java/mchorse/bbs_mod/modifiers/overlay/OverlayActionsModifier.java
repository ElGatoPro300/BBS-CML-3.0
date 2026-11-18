package mchorse.bbs_mod.modifiers.overlay;

import mchorse.bbs_mod.modifiers.model.Modifier;
import mchorse.bbs_mod.resources.Link;

/**
 * A layer on the actions of a model form (the slots that map to animations): one keyed track whose keys say, per slot, which
 * fields are overridden (see {@link OverlayActionsTrack}). It holds no value of its own; the keys live in the keyframe maps of
 * the host. The merge with the layers below is {@code ActionOverlayMath}.
 */
public class OverlayActionsModifier extends Modifier
{
    @Override
    public Link getType()
    {
        return OverlayActionsModifierType.ID;
    }
}

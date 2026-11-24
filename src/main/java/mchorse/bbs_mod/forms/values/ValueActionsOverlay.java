package mchorse.bbs_mod.forms.values;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * The neutral value a track of an Action Overlay carries in the timeline: it tells the key editor which form the track is about
 * (through its parent) and starts a new key empty ({@code <none>} for every slot).
 */
public class ValueActionsOverlay extends BaseKeyframeFactoryValue<ActionsOverlay>
{
    public ValueActionsOverlay(String id, ActionsOverlay value)
    {
        super(id, KeyframeFactories.ACTIONS_OVERLAY, value);
    }
}

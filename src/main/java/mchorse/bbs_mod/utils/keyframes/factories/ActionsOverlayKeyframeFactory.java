package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.animation.ActionsOverlay;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * The keys of an Action Overlay: for each slot, the fields it overrides. Like the actions track of a form it works by steps (the
 * key before the playhead rules until the next one), and it is a sibling of {@link ActionsConfigKeyframeFactory} because a
 * config cannot say that a field is not marked.
 */
public class ActionsOverlayKeyframeFactory implements IKeyframeFactory<ActionsOverlay>
{
    @Override
    public ActionsOverlay fromData(BaseType data)
    {
        ActionsOverlay overlay = new ActionsOverlay();

        if (data.isMap())
        {
            overlay.fromData(data.asMap());
        }

        return overlay;
    }

    @Override
    public BaseType toData(ActionsOverlay value)
    {
        return value.toData();
    }

    @Override
    public ActionsOverlay createEmpty()
    {
        return new ActionsOverlay();
    }

    @Override
    public ActionsOverlay copy(ActionsOverlay value)
    {
        return value.copy();
    }

    @Override
    public ActionsOverlay interpolate(ActionsOverlay preA, ActionsOverlay a, ActionsOverlay b, ActionsOverlay postB, IInterp interpolation, float x)
    {
        return a;
    }
}

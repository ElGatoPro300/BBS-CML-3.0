package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.utils.interps.IInterp;

/** Between two keyframes it keeps both, as each one can be of another actor. */
public class ActorLinkKeyframeFactory implements IKeyframeFactory<ActorLink>
{
    @Override
    public ActorLink fromData(BaseType data)
    {
        ActorLink link = new ActorLink();

        if (data != null && data.isMap())
        {
            link.fromData(data.asMap());
        }

        return link;
    }

    @Override
    public BaseType toData(ActorLink value)
    {
        return value.toData();
    }

    @Override
    public ActorLink createEmpty()
    {
        return new ActorLink();
    }

    @Override
    public ActorLink copy(ActorLink value)
    {
        ActorLink link = value.copy();

        link.previous = value.previous == null ? null : value.previous.copy();
        link.blend = value.blend;

        return link;
    }

    @Override
    public ActorLink interpolate(ActorLink preA, ActorLink a, ActorLink b, ActorLink postB, IInterp interpolation, float x)
    {
        ActorLink link = b.copy();

        if (!a.equals(b))
        {
            link.previous = a.copy();
            link.blend = interpolation.interpolate(0F, 1F, x);
        }

        return link;
    }
}

package mchorse.bbs_mod.forms.values;

import mchorse.bbs_mod.forms.forms.utils.ActorLink;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ValueActorLink extends BaseKeyframeFactoryValue<ActorLink>
{
    public ValueActorLink(String id)
    {
        super(id, KeyframeFactories.ACTOR_LINK, new ActorLink());
    }
}

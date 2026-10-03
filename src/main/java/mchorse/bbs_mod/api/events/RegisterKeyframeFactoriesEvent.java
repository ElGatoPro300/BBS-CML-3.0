package mchorse.bbs_mod.api.events;

import mchorse.bbs_mod.utils.keyframes.factories.IKeyframeFactory;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/**
 * Posted on both sides once BBS has registered its built-in keyframe value types.
 */
public class RegisterKeyframeFactoriesEvent
{
    public void register(String key, IKeyframeFactory factory)
    {
        KeyframeFactories.FACTORIES.put(key, factory);
    }
}

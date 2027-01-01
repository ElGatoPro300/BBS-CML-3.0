package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import mchorse.bbs_mod.utils.keyframes.factories.TransformKeyframeFactory;
import mchorse.bbs_mod.utils.pose.Transform;

public class ValueTransform extends BaseKeyframeFactoryValue<Transform>
{
    public ValueTransform(String id, Transform transform)
    {
        this(id, KeyframeFactories.TRANSFORM, transform);
    }

    /** @param factory the one of a transform that has something more */
    public ValueTransform(String id, TransformKeyframeFactory factory, Transform transform)
    {
        super(id, factory, transform);
    }
}

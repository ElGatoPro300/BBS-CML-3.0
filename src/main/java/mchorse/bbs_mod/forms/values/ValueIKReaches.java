package mchorse.bbs_mod.forms.values;

import mchorse.bbs_mod.cubic.ik.IKReaches;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ValueIKReaches extends BaseKeyframeFactoryValue<IKReaches>
{
    public ValueIKReaches(String id)
    {
        super(id, KeyframeFactories.IK_REACH, new IKReaches());
    }
}

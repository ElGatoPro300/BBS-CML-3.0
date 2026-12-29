package mchorse.bbs_mod.settings.values.core;

import mchorse.bbs_mod.forms.path.PathPoints;
import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public class ValuePathPoints extends BaseKeyframeFactoryValue<PathPoints>
{
    public ValuePathPoints(String id, PathPoints value)
    {
        super(id, KeyframeFactories.PATH_POINTS, value);
    }
}

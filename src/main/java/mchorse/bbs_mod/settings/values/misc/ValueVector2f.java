package mchorse.bbs_mod.settings.values.misc;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

import org.joml.Vector2f;

public class ValueVector2f extends BaseKeyframeFactoryValue<Vector2f>
{
    public ValueVector2f(String id, Vector2f value)
    {
        super(id, KeyframeFactories.VECTOR2F, value);
    }
}

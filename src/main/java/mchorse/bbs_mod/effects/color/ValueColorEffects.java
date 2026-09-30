package mchorse.bbs_mod.effects.color;

import mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

public final class ValueColorEffects extends BaseKeyframeFactoryValue<ColorEffects>
{
    public ValueColorEffects(String id)
    {
        super(id, KeyframeFactories.COLOR_EFFECTS, ColorEffects.DEFAULT);
    }
}

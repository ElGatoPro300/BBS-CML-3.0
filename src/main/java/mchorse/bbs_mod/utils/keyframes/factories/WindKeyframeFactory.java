package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.physics.WindControl;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.utils.interps.IInterp;

/**
 * Keyframe value holding the global WindControl.
 */
public class WindKeyframeFactory implements IKeyframeFactory<WindControl>
{
    private WindControl i = new WindControl();

    @Override
    public WindControl fromData(BaseType data)
    {
        WindControl control = new WindControl();

        if (data.isMap())
        {
            control.fromData(data.asMap());
        }

        return control;
    }

    @Override
    public BaseType toData(WindControl value)
    {
        return value.toData();
    }

    @Override
    public WindControl createEmpty()
    {
        return new WindControl();
    }

    @Override
    public WindControl copy(WindControl value)
    {
        return value.copy();
    }

    @Override
    public WindControl interpolate(WindControl preA, WindControl a, WindControl b, WindControl postB, IInterp interpolation, float x)
    {
        if (a == null || b == null)
        {
            return this.i;
        }

        WindControl pre = preA == null ? a : preA;
        WindControl post = postB == null ? b : postB;

        this.i.lerp(pre, a, b, post, interpolation, x);

        return this.i;
    }
}

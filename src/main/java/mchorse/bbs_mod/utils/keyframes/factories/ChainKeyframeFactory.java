package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.chains.ChainControl;
import mchorse.bbs_mod.cubic.chains.ChainControls;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.utils.interps.IInterp;

import java.util.HashSet;
import java.util.Set;

/**
 * Keyframe factory for a solver track's per-chain scalars.
 */
public abstract class ChainKeyframeFactory <C extends ChainControl<C>, S extends ChainControls<C, S>> implements IKeyframeFactory<S>
{
    private final Set<String> keys = new HashSet<>();
    private S interpolated;

    @Override
    public S fromData(BaseType data)
    {
        S controls = this.createEmpty();

        if (data.isMap())
        {
            controls.fromData(data.asMap());
        }

        return controls;
    }

    @Override
    public BaseType toData(S value)
    {
        return value.toData();
    }

    @Override
    public S copy(S value)
    {
        return value.copy();
    }

    @Override
    public S interpolate(S preA, S a, S b, S postB, IInterp interpolation, float x)
    {
        if (this.interpolated == null)
        {
            this.interpolated = this.createEmpty();
        }

        this.collect(preA, a, b, postB);
        this.interpolated.clear();

        for (String key : this.keys)
        {
            C cPreA = preA == null ? null : preA.get(key);
            C cA = a == null ? null : a.get(key);
            C cB = b == null ? null : b.get(key);
            C cPostB = postB == null ? null : postB.get(key);
            C c = this.interpolated.get(key);

            c.lerp(cPreA, cA, cB, cPostB, interpolation, x);
        }

        return this.interpolated;
    }

    private void collect(S preA, S a, S b, S postB)
    {
        this.keys.clear();

        if (preA != null && preA != a)
        {
            this.keys.addAll(preA.getKeys());
        }

        if (a != null)
        {
            this.keys.addAll(a.getKeys());
        }

        if (b != null)
        {
            this.keys.addAll(b.getKeys());
        }

        if (postB != null && postB != b)
        {
            this.keys.addAll(postB.getKeys());
        }
    }
}

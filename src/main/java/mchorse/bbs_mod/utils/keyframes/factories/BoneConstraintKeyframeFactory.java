package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.data.types.MapType;
import mchorse.bbs_mod.utils.interps.IInterp;

public class BoneConstraintKeyframeFactory implements IKeyframeFactory<BoneConstraint>
{
    private BoneConstraint i = new BoneConstraint();

    @Override
    public BoneConstraint fromData(BaseType data)
    {
        BoneConstraint constraint = new BoneConstraint();

        if (data instanceof MapType map)
        {
            constraint.fromData(map);
        }

        return constraint;
    }

    @Override
    public BaseType toData(BoneConstraint value)
    {
        return value.toData();
    }

    @Override
    public BoneConstraint createEmpty()
    {
        return new BoneConstraint();
    }

    @Override
    public BoneConstraint copy(BoneConstraint value)
    {
        return value.copy();
    }

    @Override
    public BoneConstraint interpolate(BoneConstraint preA, BoneConstraint a, BoneConstraint b, BoneConstraint postB, IInterp interpolation, float x)
    {
        this.i.lerp(preA, a, b, postB, interpolation, x);

        return this.i;
    }
}

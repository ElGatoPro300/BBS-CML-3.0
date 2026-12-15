package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.constraints.BoneConstraint;
import mchorse.bbs_mod.cubic.constraints.BoneConstraints;

public class BoneConstraintsKeyframeFactory extends ChainKeyframeFactory<BoneConstraint, BoneConstraints>
{
    @Override
    public BoneConstraints createEmpty()
    {
        return new BoneConstraints();
    }
}

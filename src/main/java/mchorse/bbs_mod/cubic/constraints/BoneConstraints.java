package mchorse.bbs_mod.cubic.constraints;

import mchorse.bbs_mod.cubic.chains.ChainControls;

/** The constraints track's keyframe value: the {@link BoneConstraint} of each bone the keyframe mentions, keyed by bone. */
public class BoneConstraints extends ChainControls<BoneConstraint, BoneConstraints>
{
    @Override
    protected BoneConstraints createControls()
    {
        return new BoneConstraints();
    }

    @Override
    protected BoneConstraint createControl()
    {
        return new BoneConstraint();
    }

    @Override
    protected String getDataKey()
    {
        return "constraints";
    }
}

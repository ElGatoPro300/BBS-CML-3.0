package mchorse.bbs_mod.utils.keyframes.factories;

import mchorse.bbs_mod.cubic.ik.IKReach;
import mchorse.bbs_mod.cubic.ik.IKReaches;

public class IKReachKeyframeFactory extends ChainKeyframeFactory<IKReach, IKReaches>
{
    @Override
    public IKReaches createEmpty()
    {
        return new IKReaches();
    }
}

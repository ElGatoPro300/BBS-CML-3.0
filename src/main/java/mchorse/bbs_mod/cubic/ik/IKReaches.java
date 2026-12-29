package mchorse.bbs_mod.cubic.ik;

import mchorse.bbs_mod.cubic.chains.ChainControls;

/** What the chains of a model reach for in other actors, by the bone at the tip of each chain. */
public class IKReaches extends ChainControls<IKReach, IKReaches>
{
    /** The track of a form. */
    public static final String TRACK = "ik_reach";

    @Override
    protected IKReaches createControls()
    {
        return new IKReaches();
    }

    @Override
    protected IKReach createControl()
    {
        return new IKReach();
    }

    @Override
    protected String getDataKey()
    {
        return TRACK;
    }
}

package mchorse.bbs_mod.platform;

import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

/** What Iris is told of the framebuffers. */
public final class IrisTargets
{
    private IrisTargets()
    {}

    /** Tells the pipeline whether what is drawn goes to the framebuffer of the game. */
    public static void setMain(WorldRenderingPipeline pipeline, boolean main)
    {
        pipeline.setIsMainBound(main);
    }
}

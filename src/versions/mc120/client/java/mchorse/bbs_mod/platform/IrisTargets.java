package mchorse.bbs_mod.platform;

import net.irisshaders.iris.pipeline.ShaderRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;

import java.lang.reflect.Method;

/** What Iris is told of the framebuffers. */
public final class IrisTargets
{
    private static Method setIsMainBoundMethod;
    private static boolean setIsMainBoundResolved;

    private IrisTargets()
    {}

    /** Tells the pipeline whether what is drawn goes to the framebuffer of the game. */
    public static void setMain(WorldRenderingPipeline pipeline, boolean main)
    {
        if (!setIsMainBoundResolved)
        {
            setIsMainBoundResolved = true;

            try
            {
                setIsMainBoundMethod = pipeline.getClass().getMethod("setIsMainBound", boolean.class);
            }
            catch (Throwable e)
            {
                try
                {
                    setIsMainBoundMethod = ShaderRenderingPipeline.class.getMethod("setIsMainBound", boolean.class);
                }
                catch (Throwable ignored)
                {}
            }
        }

        if (setIsMainBoundMethod != null)
        {
            try
            {
                setIsMainBoundMethod.invoke(pipeline, main);
            }
            catch (Throwable ignored)
            {}
        }
    }
}

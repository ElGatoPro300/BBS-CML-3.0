package mchorse.bbs_mod.spike;

import mchorse.bbs_mod.mixin.client.iris.IrisRenderingPipelineAccessor;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.framebuffer.GlFramebuffer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;

/** Temporary, see {@link ShaderSpike}: the picture and the depth of the active pack. Only loaded with a pack on. */
final class SpikeIrisTarget
{
    private SpikeIrisTarget()
    {}

    /** @return the colour and the depth texture the pack is drawing its scene into, or {@code null} */
    static int[] scene()
    {
        if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline))
        {
            return null;
        }

        IrisRenderingPipelineAccessor accessor = (IrisRenderingPipelineAccessor) pipeline;
        GlFramebuffer framebuffer = pipeline.isBeforeTranslucent ? accessor.bbs$defaultFB() : accessor.bbs$defaultFBAlt();
        IrisDepthBridge.SceneDepth depth = IrisDepthBridge.sceneDepth();

        return framebuffer == null || depth == null ? null : new int[] {framebuffer.getColorAttachment(0), depth.texture()};
    }

    /** @return whether a texture is the one the pack keeps its scene in right now */
    static boolean isScene(int texture)
    {
        int[] scene = scene();

        return scene != null && scene[0] == texture;
    }
}

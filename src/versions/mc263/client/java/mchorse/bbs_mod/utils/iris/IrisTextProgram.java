package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.platform.Programs;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.pipeline.programs.ShaderKey;

/**
 * The program the active shader pack draws the text layers with. The program the game reports for text is its own one (the pack swaps it at the moment
 * of the draw), so the one of the pack is read from its shader map. Every Iris class this needs stays in this file.
 */
public final class IrisTextProgram
{
    private IrisTextProgram()
    {}

    /** @return the program of the pack for the text layers, or {@code null} when there is no pack or the Iris internals changed */
    public static GpuProgram get()
    {
        try
        {
            WorldRenderingPipeline pipeline = Iris.getPipelineManager().getPipelineNullable();

            if (!(pipeline instanceof IrisRenderingPipeline irisPipeline) || irisPipeline.getShaderMap() == null)
            {
                return null;
            }

            return Programs.of(IrisShaderBridge.resolve(irisPipeline.getShaderMap().getShader(ShaderKey.TEXT)));
        }
        catch (Throwable ignored)
        {
            return null;
        }
    }
}

package mchorse.bbs_mod.utils.iris;

import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** The pipeline of the text layers while the active shader pack draws them with a program of its own. */
public final class IrisTextProgram
{
    private static final RenderPipeline TEXT = RenderPipelines.text(new RenderPipelines.TextParameters(TextRenderPipelineVariant.WORLD, null));

    private IrisTextProgram()
    {}

    /** @return the pipeline of the text layers, or {@code null} when no pack draws them */
    public static RenderPipeline get()
    {
        return IrisUtils.hasShaderOverride(TEXT) ? TEXT : null;
    }
}

package mchorse.bbs_mod.utils.iris;

import mchorse.bbs_mod.graphics.GpuProgram;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;

import com.mojang.blaze3d.pipeline.RenderPipeline;

/** The pipeline of the text layers while the active shader pack draws them with a program of its own. */
public final class IrisTextProgram
{
    private static final RenderPipeline TEXT = RenderPipelines.text(new RenderPipelines.TextParameters(TextRenderPipelineVariant.WORLD, null));

    private IrisTextProgram()
    {}

    /** @return the program of the pack for the text layers, or {@code null} when there is no pack or the Iris internals changed */
    public static GpuProgram get()
    {
        return IrisUtils.hasShaderOverride(TEXT) ? TEXT : null;
    }
}

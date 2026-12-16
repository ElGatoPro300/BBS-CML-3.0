package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.mixin.client.RenderLayerAccessor;
import mchorse.bbs_mod.mixin.client.RenderSetupPipelineAccessor;

import net.minecraft.client.renderer.oit.OitStage;
import net.minecraft.client.renderer.rendertype.PreparedRenderType;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

public final class RenderPipelineUtils
{
    /**
     * Declares the same uniform resources as the source shader without inheriting
     * its geometry, shader defines, blending or depth policy.
     */
    public static RenderPipeline.Builder withUniforms(RenderPipeline source)
    {
        RenderPipeline.Builder builder = RenderPipeline.builder();

        for (BindGroupLayout layout : source.getBindGroupLayouts())
        {
            builder.withBindGroupLayout(layout);
        }

        return builder;
    }

    /**
     * Creates a layer that sorts its geometry on upload when the pipeline allows it.
     * Since 26.2 vanilla only sorts quads and throws for any other topology.
     */
    public static RenderPipeline pipeline(RenderType layer)
    {
        RenderSetup setup = ((RenderLayerAccessor) layer).bbs$getRenderSetup();

        return ((RenderSetupPipelineAccessor) (Object) setup).bbs$getPipelineProvider().apply(OitStage.DEPTH_BOUNDS);
    }

    public static RenderPipeline pipeline(PreparedRenderType target)
    {
        return target.pipelineProvider().apply(OitStage.DEPTH_BOUNDS);
    }

    public static RenderType sortedLayer(String name, RenderPipeline pipeline)
    {
        RenderSetup.RenderSetupBuilder builder = RenderSetup.nonOitBuilder(pipeline);

        if (pipeline.getPrimitiveTopology() == PrimitiveTopology.QUADS)
        {
            builder.sortOnUpload();
        }

        return RenderType.create(name, builder.createRenderSetup());
    }

    private RenderPipelineUtils()
    {}
}

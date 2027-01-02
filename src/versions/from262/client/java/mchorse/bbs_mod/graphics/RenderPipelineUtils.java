package mchorse.bbs_mod.graphics;

import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;

import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexFormat;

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
    public static RenderType sortedLayer(String name, RenderPipeline pipeline)
    {
        RenderSetup.RenderSetupBuilder builder = RenderSetup.builder(pipeline);

        if (pipeline.getPrimitiveTopology() == VertexFormat.Mode.QUADS)
        {
            builder.sortOnUpload();
        }

        return RenderType.create(name, builder.createRenderSetup());
    }

    private RenderPipelineUtils()
    {}
}

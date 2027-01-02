package mchorse.bbs_mod.graphics;

import net.minecraft.client.renderer.BindGroupLayouts;

import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.shaders.UniformType;

/**
 * Shared uniform and sampler declarations for BBS pipelines.
 *
 * <p>Since 26.2 a pipeline only receives uniform block bindings and sampler units
 * for resources declared through {@link BindGroupLayout}s, and vanilla keeps its
 * snippets private, so BBS mirrors the ones it relies on here.</p>
 */
public final class PipelineSnippets
{
    /** DynamicTransforms and Projection. */
    public static final RenderPipeline.Snippet MATRICES_PROJECTION = RenderPipeline.builder()
        .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .buildSnippet();

    /** Globals, DynamicTransforms, Projection and Fog. */
    public static final RenderPipeline.Snippet MATRICES_FOG = RenderPipeline.builder()
        .withBindGroupLayout(BindGroupLayouts.GLOBALS)
        .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .buildSnippet();

    /** {@link #MATRICES_FOG} plus Lighting. */
    public static final RenderPipeline.Snippet MATRICES_FOG_LIGHT_DIR = RenderPipeline.builder(MATRICES_FOG)
        .withBindGroupLayout(BindGroupLayouts.LIGHTING)
        .buildSnippet();

    public static final BindGroupLayout SAMPLER0_SAMPLER2 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler2")
        .build();

    public static final BindGroupLayout SAMPLER0_SAMPLER3 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler3")
        .build();

    public static final BindGroupLayout SAMPLER0_SAMPLER2_SAMPLER3 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler2")
        .withSampler("Sampler3")
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER3 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withSampler("Sampler2")
        .withSampler("Sampler3")
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER4 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withSampler("Sampler2")
        .withSampler("Sampler3")
        .withSampler("Sampler4")
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER7 = BindGroupLayout.builder()
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withSampler("Sampler2")
        .withSampler("Sampler3")
        .withSampler("Sampler4")
        .withSampler("Sampler5")
        .withSampler("Sampler6")
        .withSampler("Sampler7")
        .build();

    public static final BindGroupLayout SUBTITLE_PARAMETERS = BindGroupLayout.builder()
        .withUniform("SubtitleParameters", UniformType.UNIFORM_BUFFER)
        .build();

    private PipelineSnippets()
    {}
}

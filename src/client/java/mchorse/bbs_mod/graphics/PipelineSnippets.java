package mchorse.bbs_mod.graphics;

import net.minecraft.client.renderer.BindGroupLayouts;

import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;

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
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .buildSnippet();

    /** Globals, DynamicTransforms, Projection and Fog. */
    public static final RenderPipeline.Snippet MATRICES_FOG = RenderPipeline.builder()
        .withBindGroupLayout(BindGroupLayouts.GLOBALS)
        .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
        .withBindGroupLayout(BindGroupLayouts.PROJECTION)
        .withBindGroupLayout(BindGroupLayouts.FOG)
        .buildSnippet();

    /** {@link #MATRICES_FOG} plus Lighting. */
    public static final RenderPipeline.Snippet MATRICES_FOG_LIGHT_DIR = RenderPipeline.builder(MATRICES_FOG)
        .withBindGroupLayout(BindGroupLayouts.LIGHTING)
        .buildSnippet();

    public static final BindGroupLayout SAMPLER0_SAMPLER2 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout SAMPLER0_SAMPLER3 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout SAMPLER0_SAMPLER2_SAMPLER3 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER3 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER4 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout SAMPLER0_TO_SAMPLER7 = BindGroupLayout.builder()
        .withUniform("Sampler0", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler1", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler2", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler3", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler5", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler6", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler7", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout BBS_MASK_TEXTURE = BindGroupLayout.builder()
        .withUniform("bbsMaskTexture", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    public static final BindGroupLayout FRAMEBUFFER_MATERIAL_TEXTURES = BindGroupLayout.builder()
        .withUniform("Sampler4", UniformType.COMBINED_IMAGE_SAMPLER)
        .withUniform("Sampler5", UniformType.COMBINED_IMAGE_SAMPLER)
        .build();

    private PipelineSnippets()
    {}
}

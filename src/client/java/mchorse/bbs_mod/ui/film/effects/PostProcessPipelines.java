package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;

/**
 * Shared RenderPearl pipelines and std140 uniform blocks for all fullscreen film post-processing effects.
 */
public final class PostProcessPipelines
{
    public static final UniformBlock BLOOM = UniformBlock.builder("BBSPostBloom")
        .vec3("u_params")
        .vec3("u_dirtColor")
        .vec2("u_dirtSize")
        .floatField("u_dirtStrength")
        .intField("u_mode")
        .floatField("u_strength")
        .build();

    public static final UniformBlock SCREEN_BLUR = UniformBlock.builder("BBSPostScreenBlur")
        .intField("u_mode")
        .floatField("u_blend")
        .build();

    public static final UniformBlock CINEMATIC_DEPTH = UniformBlock.builder("BBSPostCinematicDepth")
        .vec3("u_underwaterColor")
        .vec2("u_texelSize")
        .vec2("u_projection")
        .floatField("u_aspect")
        .floatField("u_time")
        .floatField("u_hasDepth")
        .floatField("u_underwaterStrength")
        .floatField("u_underwaterDistortion")
        .floatField("u_underwaterCaustics")
        .floatField("u_underwaterFog")
        .build();

    public static final UniformBlock CAMERA_FOCUS = UniformBlock.builder("BBSPostCameraFocus")
        .vec2("u_texelSize")
        .vec2("u_projection")
        .floatField("u_strength")
        .floatField("u_distance")
        .floatField("u_sharp")
        .floatField("u_autofocus")
        .floatField("u_focalLength")
        .floatField("u_aperture")
        .build();

    public static final UniformBlock OPTICAL_DISTORTION = UniformBlock.builder("BBSPostOpticalDistortion")
        .vec2("u_aberrationCenter")
        .floatField("u_time")
        .floatField("u_lensDistortion")
        .floatField("u_lensRadiusX")
        .floatField("u_lensRadiusY")
        .floatField("u_lensHardness")
        .floatField("u_lensSharpen")
        .floatField("u_aberration")
        .floatField("u_aberrationAngle")
        .floatField("u_aberrationDirectional")
        .floatField("u_aberrationRadius")
        .floatField("u_aberrationHardness")
        .floatField("u_aberrationBalance")
        .floatField("u_aberrationGreen")
        .floatField("u_aberrationSpectrum")
        .floatField("u_vhs")
        .floatField("u_radialBlur")
        .floatField("u_rain")
        .floatField("u_heatStrength")
        .floatField("u_heatSpeed")
        .floatField("u_heatScale")
        .build();

    public static final UniformBlock COLOR_GRADE = UniformBlock.builder("BBSPostColorGrade")
        .vec3("u_levels")
        .vec3("u_lift")
        .vec3("u_gamma")
        .vec3("u_gain")
        .vec3("u_gradientColorA")
        .vec3("u_gradientColorB")
        .vec3("u_vigColor")
        .vec3("u_grain")
        .vec3("u_filmFinish")
        .vec2("u_whiteBalance")
        .vec2("u_vignette")
        .vec2("u_filmCurve")
        .floatField("u_aspect")
        .floatField("u_time")
        .floatField("u_exposure")
        .floatField("u_brightness")
        .floatField("u_contrast")
        .floatField("u_saturation")
        .floatField("u_vibrance")
        .floatField("u_hue")
        .floatField("u_invert")
        .floatField("u_gradientStrength")
        .floatField("u_gradientAngle")
        .build();

    public static final UniformBlock STYLIZED = UniformBlock.builder("BBSPostStylized")
        .vec4("u_pixelate")
        .vec4("u_speedlines")
        .vec4("u_halftoneDepth")
        .vec4("u_crt")
        .vec3("u_glitch")
        .vec3("u_speedlinesColor")
        .vec3("u_halftone")
        .vec3("u_halftoneComic")
        .vec2("u_texelSize")
        .vec2("u_projection")
        .floatField("u_hasDepth")
        .floatField("u_aspect")
        .floatField("u_time")
        .floatField("u_seed")
        .build();

    public static final UniformBlock IMPACT_FRAME = UniformBlock.builder("BBSPostImpactFrame")
        .vec3("u_darkColor")
        .vec3("u_lightColor")
        .vec3("u_coreColor")
        .vec2("u_texelSize")
        .vec2("u_center")
        .vec2("u_projection")
        .floatField("u_aspect")
        .floatField("u_seed")
        .floatField("u_hasDepth")
        .floatField("u_depthFar")
        .floatField("u_strength")
        .floatField("u_threshold")
        .floatField("u_contrast")
        .floatField("u_edgeStrength")
        .floatField("u_edgeThickness")
        .floatField("u_blastRadius")
        .floatField("u_raysStrength")
        .floatField("u_raysDensity")
        .floatField("u_smearStrength")
        .floatField("u_lightningStrength")
        .floatField("u_slashStrength")
        .floatField("u_slashAngle")
        .floatField("u_slashWidth")
        .floatField("u_depthSplit")
        .floatField("u_depthCutoff")
        .floatField("u_coreGlow")
        .floatField("u_invert")
        .build();

    public static final UniformBlock SWIRL = UniformBlock.builder("BBSPostSwirl")
        .vec2("u_swirl")
        .floatField("u_aspect")
        .build();

    public static final UniformBlock CARTOON = UniformBlock.builder("BBSPostCartoon")
        .vec4("u_paint")
        .vec3("u_dots")
        .vec2("u_size")
        .floatField("u_strength")
        .floatField("u_edges")
        .build();

    public static final UniformBlock SCENE_OUTLINE = UniformBlock.builder("BBSPostSceneOutline")
        .vec4("u_projection")
        .vec3("u_color")
        .vec2("u_size")
        .vec2("u_depth")
        .vec2("u_normal")
        .floatField("u_strength")
        .floatField("u_radius")
        .floatField("u_useNormal")
        .intField("u_blend")
        .build();

    public static final UniformBlock PIXEL_SORT = UniformBlock.builder("BBSPostPixelSort")
        .vec2("u_range")
        .floatField("u_strength")
        .intField("u_step")
        .intField("u_vertical")
        .intField("u_reverse")
        .intField("u_mode")
        .intField("u_invert")
        .build();

    public static final UniformBlock MATTE_EXTRACT = UniformBlock.builder("BBSPostMatteExtract")
        .vec2("u_lightGate")
        .floatField("u_hasEmpty")
        .floatField("u_premultiplied")
        .build();

    public static final UniformBlock MATTE_COMPOSE = UniformBlock.builder("BBSPostMatteCompose")
        .vec3("u_background")
        .floatField("u_checker")
        .floatField("u_premultiplied")
        .build();

    public static RenderPipeline bloomPipeline;
    public static RenderPipeline screenBlurPipeline;
    public static RenderPipeline cinematicDepthPipeline;
    public static RenderPipeline cameraFocusPipeline;
    public static RenderPipeline opticalDistortionPipeline;
    public static RenderPipeline colorGradePipeline;
    public static RenderPipeline stylizedPipeline;
    public static RenderPipeline impactFramePipeline;
    public static RenderPipeline swirlPipeline;
    public static RenderPipeline cartoonPipeline;
    public static RenderPipeline sceneOutlinePipeline;
    public static RenderPipeline pixelSortPipeline;
    public static RenderPipeline matteExtractPipeline;
    public static RenderPipeline matteComposePipeline;

    static
    {
        BBSUniforms.register(BLOOM);
        BBSUniforms.register(SCREEN_BLUR);
        BBSUniforms.register(CINEMATIC_DEPTH);
        BBSUniforms.register(CAMERA_FOCUS);
        BBSUniforms.register(OPTICAL_DISTORTION);
        BBSUniforms.register(COLOR_GRADE);
        BBSUniforms.register(STYLIZED);
        BBSUniforms.register(IMPACT_FRAME);
        BBSUniforms.register(SWIRL);
        BBSUniforms.register(CARTOON);
        BBSUniforms.register(SCENE_OUTLINE);
        BBSUniforms.register(PIXEL_SORT);
        BBSUniforms.register(MATTE_EXTRACT);
        BBSUniforms.register(MATTE_COMPOSE);
    }

    private PostProcessPipelines()
    {}

    public static void init()
    {
        bloomPipeline = register("post_bloom", "core/bloom", BLOOM, BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2);
        screenBlurPipeline = register("post_screen_blur", "core/screen_blur", SCREEN_BLUR, BindGroupLayouts.SAMPLER0_SAMPLER1);
        cinematicDepthPipeline = register("post_cinematic_depth", "core/cinematic_depth", CINEMATIC_DEPTH, BindGroupLayouts.SAMPLER0_SAMPLER1);
        cameraFocusPipeline = register("post_camera_focus", "core/camera_focus", CAMERA_FOCUS, BindGroupLayouts.SAMPLER0_SAMPLER1);
        opticalDistortionPipeline = register("post_optical_distortion", "core/optical_distortion", OPTICAL_DISTORTION, BindGroupLayouts.SAMPLER0);
        colorGradePipeline = register("post_color_grade", "core/color_grade", COLOR_GRADE, BindGroupLayouts.SAMPLER0);
        stylizedPipeline = register("post_stylized", "core/stylized", STYLIZED, BindGroupLayouts.SAMPLER0_SAMPLER1);
        impactFramePipeline = register("post_impact_frame", "core/impact_frame", IMPACT_FRAME, BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2);
        swirlPipeline = register("post_scene_swirl", "core/scene_swirl", SWIRL, BindGroupLayouts.SAMPLER0);
        cartoonPipeline = register("post_scene_cartoon", "core/scene_cartoon", CARTOON, BindGroupLayouts.SAMPLER0);
        sceneOutlinePipeline = register("post_scene_outline", "core/scene_outline", SCENE_OUTLINE, BindGroupLayouts.SAMPLER0_SAMPLER1);
        pixelSortPipeline = register("post_pixel_sort", "core/pixel_sort", PIXEL_SORT, BindGroupLayouts.SAMPLER0_SAMPLER1);
        matteExtractPipeline = register("post_matte_extract", "core/matte_extract", MATTE_EXTRACT, PipelineSnippets.SAMPLER0_TO_SAMPLER3);
        matteComposePipeline = register("post_matte_compose", "core/matte_compose", MATTE_COMPOSE, BindGroupLayouts.SAMPLER0_SAMPLER1);
    }

    private static RenderPipeline register(String id, String fragment, UniformBlock block, BindGroupLayout samplers)
    {
        return BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/" + id))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, fragment))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .withBindGroupLayout(block.getLayout())
            .withBindGroupLayout(samplers)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());
    }
}

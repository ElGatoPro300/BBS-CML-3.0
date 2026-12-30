package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.PipelineVariants;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class BBSShaders
{
    private static final BlendFunction ADDITIVE_RGB = new BlendFunction(
        SourceFactor.SRC_ALPHA, DestFactor.ONE,
        SourceFactor.ZERO, DestFactor.ONE
    );

    private static final RenderPipeline SOFT_ARMOR_GLINT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
        .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/soft_armor_glint"))
        .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withBlend(BlendFunction.GLINT)
        .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
        .withDepthWrite(false)
        .withCull(false)
        .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
        .build());

    private static final Map<ShaderProgram, RenderPipeline> PIPELINES = new IdentityHashMap<>();

    public static final List<Runnable> LOADERS = new ArrayList<>();

    public static RenderPipeline modelPipeline;
    public static RenderPipeline flatImagePipeline;
    public static RenderPipeline flatColorPipeline;
    public static RenderPipeline modelCapturePipeline;
    public static RenderPipeline textModelPipeline;
    public static RenderPipeline textEmissionPipeline;
    public static RenderPipeline textGlowCapturePipeline;
    public static RenderPipeline colorEffectsPipeline;
    public static RenderPipeline glowCapturePipeline;
    public static RenderPipeline glowVisibilityPipeline;
    public static RenderPipeline glowBlurPipeline;
    public static RenderPipeline glowCompositePipeline;
    public static RenderPipeline surfaceEmissionPipeline;
    public static RenderPipeline surfaceDarkeningPipeline;
    public static RenderPipeline enchantGlintPipeline;
    public static RenderPipeline multiLinkPipeline;
    public static RenderPipeline subtitlesPipeline;
    public static RenderPipeline imageOverlayPipeline;
    public static RenderPipeline outlineMaskPipeline;
    public static RenderPipeline outlineGeometryPipeline;
    public static RenderPipeline outlineGeometryCapturePipeline;
    public static RenderPipeline outlineTilesPipeline;
    public static RenderPipeline outlineSeedPipeline;
    public static RenderPipeline outlineFloodPipeline;
    public static RenderPipeline outlineRangePipeline;
    public static RenderPipeline outlineHorizontalPipeline;
    public static RenderPipeline outlineCompositePipeline;
    public static RenderPipeline particleMaskPipeline;
    public static RenderPipeline povHandDepthPipeline;
    public static RenderPipeline uiSharpBilinearPipeline;
    public static RenderPipeline uiTextSharpPipeline;
    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static RenderPipeline textSoftPipeline;
    public static RenderPipeline textSoftBlurPipeline;
    public static RenderPipeline textSoftGuiPipeline;

    public static RenderPipeline pickerPreviewPipeline;
    public static RenderPipeline pickerBillboardPipeline;
    public static RenderPipeline pickerBillboardNoShadingPipeline;
    public static RenderPipeline pickerParticlesPipeline;
    public static RenderPipeline pickerModelsPipeline;

    private static RenderLayer colorEffectsLayer;
    private static RenderLayer outlineHorizontalLayer;
    private static RenderLayer outlineCompositeLayer;

    static
    {
        setup();
    }

    public static void setup()
    {
        /* The arrays of the colour shader have the sizes of the setting, held back by the uniform space of the card; they are
         * read here because the shaders are compiled with them */
        int requested = BBSSettings.colorEffectLimit == null ? ColorLimits.MINIMUM : BBSSettings.colorEffectLimit.get();
        int maxComponents = queryMaxFragmentUniformComponents();
        ColorLimits limits = ColorLimits.of(requested, maxComponents);

        ColorLimits.compile(limits);

        int fx = limits.shaderEffects();
        int masks = limits.masksPerEffect();

        PIPELINES.clear();
        colorEffectsLayer = null;
        outlineHorizontalLayer = null;
        outlineCompositeLayer = null;

        uiSharpBilinearPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/ui_sharp_bilinear"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build());

        uiTextSharpPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/ui_text_sharp"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS)
            .build());

        textSoftPipeline = RenderPipelines.register(softText("text_soft").build());

        textSoftBlurPipeline = RenderPipelines.register(softText("text_soft_blur").withDepthWrite(false).build());

        if (BBSRendering.isIrisLoaded())
        {
            /* A shader pack only knows the program of the game, which leaves the faintest part of a soft edge out */
            IrisFormPipelines.register(textSoftPipeline, RenderPipelines.RENDERTYPE_TEXT, true);
            IrisFormPipelines.register(textSoftBlurPipeline, RenderPipelines.RENDERTYPE_TEXT, false);
        }

        textSoftGuiPipeline = RenderPipelines.register(softText("text_soft_gui")
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .build());

        modelPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withBlend(BlendFunction.TRANSLUCENT)
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        modelCapturePipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/model_capture"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withShaderDefine("BBS_NO_DIFFUSE")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        textModelPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/text_model"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/text_model"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/text_model"))
            .withBlend(BlendFunction.TRANSLUCENT)
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS), fx, masks);

        textEmissionPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/text_emission"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withBlend(ADDITIVE_RGB)
            .withSampler("Sampler0")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS), fx, masks);

        textGlowCapturePipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/text_glow_capture"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_capture"))
            .withSampler("Sampler0")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS), fx, masks);

        enchantGlintPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/enchant_glint"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/enchant_glint"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/enchant_glint"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withBlend(BlendFunction.GLINT)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        povHandDepthPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/pov_hand_depth"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/pov_hand_depth"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        colorEffectsPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/color_effects"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/color_effects"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        glowCapturePipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_capture"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        glowVisibilityPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/glow_visibility"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_visibility"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        glowBlurPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/glow_blur"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_blur"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        glowCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/glow_composite"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_composite"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        surfaceEmissionPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        surfaceDarkeningPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        multiLinkPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/multilink"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/multilink"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/multilink"))
            .withSampler("Sampler0")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .build());

        subtitlesPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/subtitles"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/subtitles"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/subtitles"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .withUniform("SubtitleParameters", UniformType.UNIFORM_BUFFER)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build());

        imageOverlayPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/image_overlay"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/image_overlay"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/image_overlay"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .build());

        outlineMaskPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_mask"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_mask"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_mask"))
            .withSampler("Sampler0")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        outlineGeometryPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_geometry"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry"))
            .withBlend(BlendFunction.TRANSLUCENT)
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        outlineGeometryCapturePipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_geometry_capture"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_geometry"))
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS), fx, masks);

        outlineTilesPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_tiles"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_tiles"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        outlineSeedPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_seed"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_seed"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        outlineFloodPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_flood"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_flood"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        outlineRangePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_range"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_range"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        outlineHorizontalPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withSampler("Sampler4")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .build());

        outlineCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_composite"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_composite"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withSampler("Sampler4")
            .withSampler("Sampler5")
            .withSampler("Sampler6")
            .withSampler("Sampler7")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

        particleMaskPipeline = registerColorPipeline(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/particle_mask"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/particle_mask"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/particle_mask"))
            .withBlend(BlendFunction.TRANSLUCENT)
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR_LIGHT, VertexFormat.DrawMode.QUADS), fx, masks);

        pickerPreviewPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/picker_preview"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_preview"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_preview"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("UV0", VertexFormatElement.UV0).add("Color", VertexFormatElement.COLOR).add("UV1", VertexFormatElement.UV1).build(), VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .build());

        pickerBillboardPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/picker_billboard"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        pickerBillboardNoShadingPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/picker_billboard_no_shading"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_LIGHT_COLOR, VertexFormat.DrawMode.QUADS)
            .build());

        flatImagePipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/flat_image"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/flat_image"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

        flatColorPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/flat_color"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/flat_image"))
            .withSampler("Sampler0")
            .withShaderDefine("BBS_FAINT")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

        pickerParticlesPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/picker_particles"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_particles"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_particles"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS)
            .build());

        pickerModelsPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/picker_models"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/picker_models"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/picker_models"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        for (Runnable runnable : LOADERS)
        {
            runnable.run();
        }
    }

    private static int queryMaxFragmentUniformComponents()
    {
        try
        {
            if (GL.getCapabilities() != null)
            {
                return GL11.glGetInteger(GL20.GL_MAX_FRAGMENT_UNIFORM_COMPONENTS);
            }
        }
        catch (IllegalStateException ignored)
        {}

        return 0;
    }

    private static RenderPipeline.Builder softText(String name)
    {
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/" + name))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/text_soft"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/text_soft"))
            .withSampler("Sampler0")
            .withSampler("Sampler2")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS);
    }

    private static RenderPipeline registerColorPipeline(RenderPipeline.Builder builder, int fx, int masks)
    {
        return RenderPipelines.register(builder
            .withShaderDefine("BBS_FX_DEF", fx)
            .withShaderDefine("BBS_FX_MASKS_DEF", masks)
            .build());
    }

    /** The sizes the colour shader was compiled with: effects of the shader and masks per effect. */
    public static ColorLimits getColorLimits()
    {
        return ColorLimits.compiled();
    }

    public static ShaderProgram getProgram(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(pipeline);

        if (compiled instanceof CompiledShaderPipeline shaderPipeline)
        {
            ShaderProgram program = shaderPipeline.program();

            if (program != null)
            {
                PIPELINES.put(program, PipelineVariants.contractOf(pipeline));
            }

            return program;
        }

        return null;
    }

    /** Resolves a vanilla or custom pipeline through BBSRendering (respecting Iris immediate overrides). */
    public static ShaderProgram program(RenderPipeline pipeline)
    {
        ShaderProgram program = BBSRendering.getImmediateProgram(pipeline);

        if (program != null && pipeline != null)
        {
            PIPELINES.put(program, PipelineVariants.contractOf(pipeline));
        }

        return program;
    }

    public static Supplier<ShaderProgram> vanilla(RenderPipeline pipeline)
    {
        return () -> program(pipeline);
    }

    public static RenderPipeline pipelineOf(ShaderProgram program)
    {
        if (program == null)
        {
            return null;
        }

        RenderPipeline cached = PIPELINES.get(program);

        return cached != null ? cached : modelPipeline;
    }

    public static VertexFormat formatOf(ShaderProgram program)
    {
        RenderPipeline pipeline = program == null ? null : PIPELINES.get(program);

        return pipeline != null ? pipeline.getVertexFormat() : VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL;
    }

    public static boolean isPositionTextureProgram(ShaderProgram program)
    {
        return program != null && formatOf(program) == VertexFormats.POSITION_TEXTURE;
    }

    public static boolean hasUniform(ShaderProgram shader, String name)
    {
        return shader != null && shader.getGlRef() > 0 && GL20.glGetUniformLocation(shader.getGlRef(), name) >= 0;
    }

    public static void uniform(ShaderProgram shader, String name, float... values)
    {
        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getGlRef(), name);

            if (location < 0)
            {
                return;
            }

            if (values.length == 1)
            {
                GL20.glUniform1f(location, values[0]);
            }
            else if (values.length == 2)
            {
                GL20.glUniform2f(location, values[0], values[1]);
            }
            else if (values.length == 3)
            {
                GL20.glUniform3f(location, values[0], values[1], values[2]);
            }
            else if (values.length == 4)
            {
                GL20.glUniform4f(location, values[0], values[1], values[2], values[3]);
            }
        });
    }

    public static void uniformInt(ShaderProgram shader, String name, int... values)
    {
        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getGlRef(), name);

            if (location >= 0)
            {
                if (values.length == 1)
                {
                    GL20.glUniform1i(location, values[0]);
                }
                else if (values.length == 2)
                {
                    GL20.glUniform2i(location, values[0], values[1]);
                }
            }
        });
    }

    public static void uniformMatrix3(ShaderProgram shader, String name, Matrix3f matrix)
    {
        if (matrix == null)
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getGlRef(), name);

            if (location >= 0)
            {
                try (MemoryStack memory = MemoryStack.stackPush())
                {
                    GL20.glUniformMatrix3fv(location, false, matrix.get(memory.mallocFloat(9)));
                }
            }
        });
    }

    public static void uniformMatrix4(ShaderProgram shader, String name, Matrix4f matrix)
    {
        if (matrix == null)
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getGlRef(), name);

            if (location >= 0)
            {
                try (MemoryStack memory = MemoryStack.stackPush())
                {
                    GL20.glUniformMatrix4fv(location, false, matrix.get(memory.mallocFloat(16)));
                }
            }
        });
    }

    public static RenderPipeline getSoftArmorGlintPipeline()
    {
        return SOFT_ARMOR_GLINT;
    }

    public static ShaderProgram getPovHandDepth()
    {
        return getProgram(povHandDepthPipeline);
    }

    public static ShaderProgram getSoftArmorGlint()
    {
        return getProgram(SOFT_ARMOR_GLINT);
    }

    public static ShaderProgram getEnchantGlint()
    {
        return getProgram(enchantGlintPipeline);
    }

    public static ShaderProgram getModel()
    {
        return getProgram(modelPipeline);
    }

    public static ShaderProgram getModelCapture()
    {
        return getProgram(modelCapturePipeline);
    }

    public static RenderPipeline getModelCapturePipeline()
    {
        return modelCapturePipeline;
    }

    public static ShaderProgram getTextModel()
    {
        return getProgram(textModelPipeline);
    }

    public static ShaderProgram getTextEmission()
    {
        return getProgram(textEmissionPipeline);
    }

    public static ShaderProgram getTextGlowCapture()
    {
        return getProgram(textGlowCapturePipeline);
    }

    public static ShaderProgram getColorEffects()
    {
        return getProgram(colorEffectsPipeline);
    }

    public static ShaderProgram getGlowCapture()
    {
        return getProgram(glowCapturePipeline);
    }

    public static ShaderProgram getGlowVisibility()
    {
        return getProgram(glowVisibilityPipeline);
    }

    public static ShaderProgram getGlowBlur()
    {
        return getProgram(glowBlurPipeline);
    }

    public static ShaderProgram getGlowComposite()
    {
        return getProgram(glowCompositePipeline);
    }

    public static ShaderProgram getSurfaceEmission(boolean darkening)
    {
        return getProgram(darkening ? surfaceDarkeningPipeline : surfaceEmissionPipeline);
    }

    public static ShaderProgram getMultiLink()
    {
        return getProgram(multiLinkPipeline);
    }

    public static ShaderProgram getMultilinkProgram()
    {
        return getMultiLink();
    }

    public static ShaderProgram getSubtitles()
    {
        return getProgram(subtitlesPipeline);
    }

    public static ShaderProgram getSubtitlesProgram()
    {
        return getSubtitles();
    }

    public static ShaderProgram getImageOverlay()
    {
        return getProgram(imageOverlayPipeline);
    }

    public static ShaderProgram getImageOverlayProgram()
    {
        return getImageOverlay();
    }

    public static ShaderProgram getOutlineMask()
    {
        return getProgram(outlineMaskPipeline);
    }

    public static ShaderProgram getOutlineGeometry()
    {
        return getProgram(outlineGeometryPipeline);
    }

    public static ShaderProgram getOutlineGeometryCapture()
    {
        return getProgram(outlineGeometryCapturePipeline);
    }

    public static ShaderProgram getOutlineTiles()
    {
        return getProgram(outlineTilesPipeline);
    }

    public static ShaderProgram getOutlineSeed()
    {
        return getProgram(outlineSeedPipeline);
    }

    public static ShaderProgram getOutlineFlood()
    {
        return getProgram(outlineFloodPipeline);
    }

    public static ShaderProgram getOutlineRange()
    {
        return getProgram(outlineRangePipeline);
    }

    public static ShaderProgram getOutlineHorizontal()
    {
        return getProgram(outlineHorizontalPipeline);
    }

    public static ShaderProgram getOutlineComposite()
    {
        return getProgram(outlineCompositePipeline);
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static ShaderProgram getFlatImage()
    {
        return getProgram(flatImagePipeline);
    }

    /** The one of an image, but the faintest color is seen too. */
    public static ShaderProgram getFlatColor()
    {
        return getProgram(flatColorPipeline);
    }

    public static ShaderProgram getParticleMaskProgram()
    {
        return getProgram(particleMaskPipeline);
    }

    public static ShaderProgram getPickerPreviewProgram()
    {
        return getProgram(pickerPreviewPipeline);
    }

    public static ShaderProgram getPickerBillboardProgram()
    {
        return getProgram(pickerBillboardPipeline);
    }

    public static ShaderProgram getPickerBillboardNoShadingProgram()
    {
        return getProgram(pickerBillboardNoShadingPipeline);
    }

    public static ShaderProgram getPickerParticlesProgram()
    {
        return getProgram(pickerParticlesPipeline);
    }

    public static ShaderProgram getPickerModelsProgram()
    {
        return getProgram(pickerModelsPipeline);
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static ShaderProgram getUiSharpBilinear()
    {
        return getProgram(uiSharpBilinearPipeline);
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static ShaderProgram getUiTextSharp()
    {
        return getProgram(uiTextSharpPipeline);
    }

    public static RenderLayer getColorEffectsLayer()
    {
        if (colorEffectsLayer == null)
        {
            colorEffectsLayer = RenderLayer.of(BBSMod.MOD_ID + "_color_effects",
                RenderSetup.builder(colorEffectsPipeline).build());
        }

        return colorEffectsLayer;

    }

    public static RenderLayer getOutlineHorizontalLayer()
    {
        if (outlineHorizontalLayer == null)
        {
            outlineHorizontalLayer = RenderLayer.of(BBSMod.MOD_ID + "_outline_horizontal",
                RenderSetup.builder(outlineHorizontalPipeline).build());
        }

        return outlineHorizontalLayer;
    }

    public static RenderLayer getOutlineCompositeLayer()
    {
        if (outlineCompositeLayer == null)
        {
            outlineCompositeLayer = RenderLayer.of(BBSMod.MOD_ID + "_outline_composite",
                RenderSetup.builder(outlineCompositePipeline).translucent().build());
        }

        return outlineCompositeLayer;
    }

    public static void withProgram(ShaderProgram program, Consumer<ShaderProgram> consumer)
    {
        if (program == null || program.getGlRef() <= 0)
        {
            return;
        }

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(program.getGlRef());
            consumer.accept(program);
        }
        finally
        {
            GL20.glUseProgram(previousProgram);
        }
    }

    public static void registerLoader(Runnable runnable)
    {
        LOADERS.add(runnable);
    }
}

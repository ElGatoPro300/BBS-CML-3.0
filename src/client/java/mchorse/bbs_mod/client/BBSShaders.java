package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.BbsRenderPipelines;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.ui.film.effects.PostProcessPipelines;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.ShaderType;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

public class BBSShaders
{
    /** The uniform components every device of the backend gives a fragment shader. */
    private static final int MAX_UNIFORM_COMPONENTS = 4096;

    private static final BlendFunction ADDITIVE_RGB = new BlendFunction(
        BlendFactor.SRC_ALPHA, BlendFactor.ONE,
        BlendFactor.ZERO, BlendFactor.ONE
    );

    private static final BlendFunction ADDITIVE_ONE = new BlendFunction(
        BlendFactor.ONE, BlendFactor.ONE,
        BlendFactor.ZERO, BlendFactor.ONE
    );

    private static final BlendFunction DARKENING_RGB = new BlendFunction(
        BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA,
        BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA
    );

    private static final RenderPipeline SOFT_ARMOR_GLINT = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/soft_armor_glint"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
        .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
        .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
        .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
        .build());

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
    public static RenderPipeline depthCopyPipeline;
    public static RenderPipeline uiSharpBilinearPipeline;
    public static RenderPipeline uiTextSharpPipeline;
    /* What the GUI draws take: one of each, as every new one has a sorting key of its own */
    public static GuiPipeline uiSharpBilinearGui;
    public static GuiPipeline uiTextSharpGui;

    /** The text of the game, that also draws the faintest pixels of a soft edge. */
    public static RenderPipeline textSoftPipeline;
    public static RenderPipeline textSoftBlurPipeline;
    public static RenderPipeline textSoftGuiPipeline;
    public static GuiPipeline textSoftGui;
    /** Puts a part of a picture over another one as it is. */
    public static RenderPipeline pictureCopyPipeline;

    public static RenderPipeline pickerPreviewPipeline;
    public static RenderPipeline pickerBillboardPipeline;
    public static RenderPipeline pickerBillboardNoShadingPipeline;
    public static RenderPipeline pickerParticlesPipeline;
    public static RenderPipeline pickerModelsPipeline;

    private static RenderType colorEffectsLayer;
    private static RenderType outlineHorizontalLayer;
    private static RenderType outlineCompositeLayer;

    static
    {
        setup();
    }

    public static void setup()
    {
        /* The arrays of the colour shader have the sizes of the setting, held back by the uniform space; they are
         * read here because the shaders are compiled with them */
        int requested = BBSSettings.colorEffectLimit == null ? ColorLimits.MINIMUM : BBSSettings.colorEffectLimit.get();
        ColorLimits limits = ColorLimits.of(requested, MAX_UNIFORM_COMPONENTS);

        ColorLimits.compile(limits);

        int fx = limits.shaderEffects();
        int masks = limits.masksPerEffect();

        BBSUniforms.rebuildColorFx(fx, masks);
        colorEffectsLayer = null;
        outlineHorizontalLayer = null;
        outlineCompositeLayer = null;

        uiSharpBilinearPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_sharp_bilinear"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .withCull(false)
            .build());

        uiTextSharpPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_text_sharp"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .withCull(false)
            .build());

        uiSharpBilinearGui = BbsRenderPipelines.guiPipeline(uiSharpBilinearPipeline);
        uiTextSharpGui = BbsRenderPipelines.guiPipeline(uiTextSharpPipeline);

        textSoftPipeline = BbsRenderPipelines.register(softText("text_soft").build());

        textSoftBlurPipeline = BbsRenderPipelines.register(softText("text_soft_blur")
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .build());

        if (BBSRendering.isIrisLoaded())
        {
            /* A shader pack only knows the program of the game, which leaves the faintest part of a soft edge out */
            IrisFormPipelines.register(textSoftPipeline, BbsRenderPipelines.TEXT, true);
            IrisFormPipelines.register(textSoftBlurPipeline, BbsRenderPipelines.TEXT, false);
        }

        textSoftGuiPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_soft_gui"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withShaderDefine("IS_GUI")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .build());

        textSoftGui = BbsRenderPipelines.guiPipeline(textSoftGuiPipeline);

        pictureCopyPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picture_copy"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picture_copy"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        modelPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.FRAMEBUFFER_MATERIAL_TEXTURES)
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        modelCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withShaderDefine("BBS_NO_DIFFUSE")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.FRAMEBUFFER_MATERIAL_TEXTURES)
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        textModelPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_model"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        textEmissionPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withColorTargetState(new ColorTargetState(ADDITIVE_RGB))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        textGlowCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        enchantGlintPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/enchant_glint"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/enchant_glint"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/enchant_glint"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.ENCHANT_GLINT.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        povHandDepthPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/pov_hand_depth"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/pov_hand_depth"))
            .withBindGroupLayout(BBSUniforms.POV_HAND_DEPTH.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER4)
            .withColorTargetState(new ColorTargetState(Optional.empty(), 0))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        depthCopyPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/depth_copy"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/depth_copy"))
            .withColorTargetState(new ColorTargetState(Optional.empty(), 0))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, true))
            .withCull(false)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        colorEffectsPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/color_effects"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/color_effects"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.COLOR_EFFECTS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        glowVisibilityPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_visibility"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_visibility"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowBlurPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_blur"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_blur"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowCompositePipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_composite"))
            .withColorTargetState(new ColorTargetState(ADDITIVE_ONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        surfaceEmissionPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withColorTargetState(new ColorTargetState(ADDITIVE_RGB))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        surfaceDarkeningPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withColorTargetState(new ColorTargetState(DARKENING_RGB))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        multiLinkPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/multilink"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.MULTI_LINK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        subtitlesPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/subtitles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withBindGroupLayout(BBSUniforms.SUBTITLE.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        imageOverlayPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/image_overlay"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.IMAGE_OVERLAY.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineMaskPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withColorTargetState(0, ColorTargetState.DEFAULT)
            .withColorTargetState(1, ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.OUTLINE_MASK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineGeometryPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_geometry"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.OUTLINE_GEOMETRY.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        outlineGeometryCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_geometry_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.OUTLINE_GEOMETRY.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        outlineTilesPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_tiles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_tiles"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineSeedPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_seed"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_seed"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineFloodPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_flood"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_flood"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineRangePipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_range"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_range"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineHorizontalPipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER4)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineCompositePipeline = BbsRenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_composite"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER7)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        particleMaskPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/particle_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/particle_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/particle_mask"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, false))
            .withCull(false)
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.PARTICLE_MASK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.PARTICLE).withPrimitiveTopology(PrimitiveTopology.QUADS), fx, masks);

        pickerPreviewPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_preview"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, VertexFormat.builder(0)
                .addAttribute("Position", GpuFormat.RGB32_FLOAT)
                .addAttribute("UV0", GpuFormat.RG32_FLOAT)
                .addAttribute("Color", GpuFormat.RGBA8_UNORM)
                .addAttribute("UV1", GpuFormat.RG16_SINT)
                .build()).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        pickerBillboardPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        pickerBillboardNoShadingPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard_no_shading"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        flatImagePipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/flat_image"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .build());

        flatColorPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/flat_color"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withShaderDefine("BBS_FAINT")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .build());

        pickerParticlesPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_particles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        pickerModelsPipeline = BbsRenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_models"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        PostProcessPipelines.init();

        for (Runnable runnable : LOADERS)
        {
            runnable.run();
        }
    }

    private static RenderPipeline.Builder softText(String name)
    {
        return RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/" + name))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL, true))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    private static RenderPipeline registerColorPipeline(RenderPipeline.Builder builder, int fx, int masks)
    {
        return BbsRenderPipelines.register(builder
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_FX_LAYOUT)
            .withBindGroupLayout(PipelineSnippets.BBS_MASK_TEXTURE)
            .withShaderDefine("BBS_FX_DEF", fx)
            .withShaderDefine("BBS_FX_MASKS_DEF", masks)
            .build());
    }

    /** The sizes the colour shader was compiled with: effects of the shader and masks per effect. */
    public static ColorLimits getColorLimits()
    {
        return ColorLimits.compiled();
    }

    /** Resolves a vanilla or custom pipeline through BBSRendering (respecting the immediate overrides of a shader pack). */
    public static RenderPipeline program(RenderPipeline pipeline)
    {
        return BBSRendering.resolveImmediatePipeline(pipeline);
    }

    public static Supplier<RenderPipeline> vanilla(RenderPipeline pipeline)
    {
        return () -> program(pipeline);
    }

    /** @return the pipeline to draw with: the given one, or the one of the draw scope in progress when there is none */
    public static RenderPipeline pipelineOf(RenderPipeline pipeline)
    {
        if (pipeline != null)
        {
            return pipeline;
        }

        RenderPipeline current = ShaderDrawScope.getCurrentPipeline();

        return current != null ? current : modelPipeline;
    }

    public static VertexFormat formatOf(RenderPipeline pipeline)
    {
        return pipeline != null ? pipeline.getVertexFormatBinding(0) : DefaultVertexFormat.ENTITY;
    }

    public static boolean isPositionTexture(RenderPipeline pipeline)
    {
        return pipeline != null && formatOf(pipeline) == DefaultVertexFormat.POSITION_TEX;
    }

    public static boolean hasUniform(RenderPipeline pipeline, String name)
    {
        return BBSUniforms.hasField(pipeline, name);
    }

    /**
     * The field a program of the mod reads the cut of an outline by the body from (see {@code bbs_body_mask.glsl}), or {@code null} when it reads none. The programs with the colour effects share
     * one block with both fields, so having the field does not say that the program reads it.
     */
    public static String bodyMaskUniform(RenderPipeline pipeline)
    {
        Identifier fragment = pipeline == null ? null : pipeline.getShaders().get(ShaderType.FRAGMENT);

        if (fragment == null || !fragment.getNamespace().equals(BBSMod.MOD_ID))
        {
            return null;
        }

        String name = switch (fragment.getPath())
        {
            case "core/model", "core/enchant_glint" -> "UseBodyMask";
            case "core/glow_capture", "core/surface_emission", "core/outline_geometry", "core/outline_mask" -> "UseMask";
            default -> null;
        };

        return name != null && hasUniform(pipeline, name) ? name : null;
    }

    public static void uniform(String name, float... values)
    {
        BBSUniforms.setFloat(name, values);
    }

    public static void uniformInt(String name, int... values)
    {
        BBSUniforms.setInt(name, values);
    }

    public static void uniformMatrix3(String name, Matrix3f matrix)
    {
        if (matrix != null)
        {
            BBSUniforms.setMatrix3(name, matrix);
        }
    }

    public static void uniformMatrix4(String name, Matrix4f matrix)
    {
        if (matrix != null)
        {
            BBSUniforms.setMatrix4(name, matrix);
        }
    }

    public static RenderPipeline getSoftArmorGlintPipeline()
    {
        return SOFT_ARMOR_GLINT;
    }

    public static RenderPipeline getSoftArmorGlint()
    {
        return SOFT_ARMOR_GLINT;
    }

    public static RenderPipeline getEnchantGlint()
    {
        return enchantGlintPipeline;
    }

    public static RenderPipeline getModel()
    {
        return modelPipeline;
    }

    public static RenderPipeline getModelCapture()
    {
        return modelCapturePipeline;
    }

    public static RenderPipeline getModelCapturePipeline()
    {
        return modelCapturePipeline;
    }

    public static RenderPipeline getTextModel()
    {
        return textModelPipeline;
    }

    public static RenderPipeline getTextEmission()
    {
        return textEmissionPipeline;
    }

    public static RenderPipeline getTextGlowCapture()
    {
        return textGlowCapturePipeline;
    }

    public static RenderPipeline getColorEffects()
    {
        return colorEffectsPipeline;
    }

    public static RenderPipeline getGlowCapture()
    {
        return glowCapturePipeline;
    }

    public static RenderPipeline getSurfaceEmission(boolean darkening)
    {
        return darkening ? surfaceDarkeningPipeline : surfaceEmissionPipeline;
    }

    public static RenderPipeline getMultiLink()
    {
        return multiLinkPipeline;
    }

    public static RenderPipeline getMultilinkProgram()
    {
        return getMultiLink();
    }

    public static RenderPipeline getSubtitles()
    {
        return subtitlesPipeline;
    }

    public static RenderPipeline getSubtitlesProgram()
    {
        return getSubtitles();
    }

    public static RenderPipeline getImageOverlay()
    {
        return imageOverlayPipeline;
    }

    public static RenderPipeline getImageOverlayProgram()
    {
        return getImageOverlay();
    }

    public static RenderPipeline getOutlineMask()
    {
        return outlineMaskPipeline;
    }

    public static RenderPipeline getOutlineGeometry()
    {
        return outlineGeometryPipeline;
    }

    public static RenderPipeline getOutlineGeometryCapture()
    {
        return outlineGeometryCapturePipeline;
    }

    public static RenderPipeline getOutlineFlood()
    {
        return outlineFloodPipeline;
    }

    public static RenderPipeline getParticleMaskProgram()
    {
        return particleMaskPipeline;
    }

    public static RenderPipeline getPickerPreviewProgram()
    {
        return pickerPreviewPipeline;
    }

    public static RenderPipeline getPickerBillboardProgram()
    {
        return pickerBillboardPipeline;
    }

    public static RenderPipeline getPickerBillboardNoShadingProgram()
    {
        return pickerBillboardNoShadingPipeline;
    }

    public static RenderPipeline getPickerParticlesProgram()
    {
        return pickerParticlesPipeline;
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static RenderPipeline getFlatImage()
    {
        return flatImagePipeline;
    }

    /** The one of an image, but the faintest color is seen too. */
    public static RenderPipeline getFlatColor()
    {
        return flatColorPipeline;
    }

    public static RenderPipeline getPickerModelsProgram()
    {
        return pickerModelsPipeline;
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static RenderPipeline getUiSharpBilinear()
    {
        return uiSharpBilinearPipeline;
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static RenderPipeline getUiTextSharp()
    {
        return uiTextSharpPipeline;
    }

    public static RenderType getColorEffectsLayer()
    {
        if (colorEffectsLayer == null)
        {
            colorEffectsLayer = RenderType.create(BBSMod.MOD_ID + "_color_effects",
                RenderSetup.nonOitBuilder(colorEffectsPipeline).createRenderSetup());
        }

        return colorEffectsLayer;

    }

    public static RenderType getOutlineHorizontalLayer()
    {
        if (outlineHorizontalLayer == null)
        {
            outlineHorizontalLayer = RenderType.create(BBSMod.MOD_ID + "_outline_horizontal",
                RenderSetup.nonOitBuilder(outlineHorizontalPipeline).createRenderSetup());
        }

        return outlineHorizontalLayer;
    }

    public static RenderType getOutlineCompositeLayer()
    {
        if (outlineCompositeLayer == null)
        {
            outlineCompositeLayer = RenderPipelineUtils.sortedLayer(BBSMod.MOD_ID + "_outline_composite", outlineCompositePipeline);
        }

        return outlineCompositeLayer;
    }

    public static void registerLoader(Runnable runnable)
    {
        LOADERS.add(runnable);
    }
}

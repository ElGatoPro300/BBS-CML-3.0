package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.GpuProgram;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;
import mchorse.bbs_mod.modifiers.color.ColorLimits;
import mchorse.bbs_mod.platform.Programs;
import mchorse.bbs_mod.utils.iris.IrisFormPipelines;
import mchorse.bbs_mod.utils.iris.IrisTextProgram;
import mchorse.bbs_mod.utils.iris.IrisUtils;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import org.joml.Matrix3f;
import org.joml.Matrix4f;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.ShaderType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;
import org.lwjgl.system.MemoryStack;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class BBSShaders
{
    private static final BlendFunction ADDITIVE_RGB = new BlendFunction(
        BlendFactor.SRC_ALPHA, BlendFactor.ONE,
        BlendFactor.ZERO, BlendFactor.ONE
    );

    private static final RenderPipeline SOFT_ARMOR_GLINT = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/soft_armor_glint"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
        .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
        .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
        .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, false))
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
        .build());

    private static final Map<GlProgram, RenderPipeline> PIPELINES = new IdentityHashMap<>();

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

    private static RenderType colorEffectsLayer;
    private static RenderType outlineHorizontalLayer;
    private static RenderType outlineCompositeLayer;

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

        BBSUniforms.rebuildColorFx(fx, masks);
        PIPELINES.clear();
        colorEffectsLayer = null;
        outlineHorizontalLayer = null;
        outlineCompositeLayer = null;

        uiSharpBilinearPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_sharp_bilinear"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_sharp_bilinear"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .withCull(false)
            .build());

        uiTextSharpPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/ui_text_sharp"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/ui_text_sharp"))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .withCull(false)
            .build());

        textSoftPipeline = RenderPipelines.register(softText("text_soft").build());

        textSoftBlurPipeline = RenderPipelines.register(softText("text_soft_blur")
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, false))
            .build());

        if (BBSRendering.isIrisLoaded())
        {
            /* A shader pack only knows the program of the game, which leaves the faintest part of a soft edge out */
            IrisFormPipelines.register(textSoftPipeline, RenderPipelines.TEXT, true);
            IrisFormPipelines.register(textSoftBlurPipeline, RenderPipelines.TEXT, false);
        }

        textSoftGuiPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_soft_gui"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withShaderDefine("IS_GUI")
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(Optional.empty())
            .build());

        modelPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.FRAMEBUFFER_MATERIAL_TEXTURES)
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        modelCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withShaderDefine("BBS_NO_DIFFUSE")
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.FRAMEBUFFER_MATERIAL_TEXTURES)
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        textModelPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_model"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        textEmissionPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withColorTargetState(new ColorTargetState(ADDITIVE_RGB))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        textGlowCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/text_glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        enchantGlintPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/enchant_glint"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/enchant_glint"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/enchant_glint"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.ENCHANT_GLINT.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, false))
            .withCull(false)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        povHandDepthPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/pov_hand_depth"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/pov_hand_depth"))
            .withBindGroupLayout(BBSUniforms.POV_HAND_DEPTH.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER4)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        colorEffectsPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/color_effects"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/color_effects"))
            .withBindGroupLayout(BBSUniforms.COLOR_EFFECTS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        glowCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        glowVisibilityPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_visibility"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_visibility"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        glowBlurPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_blur"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_blur"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        glowCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_composite"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        surfaceEmissionPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        surfaceDarkeningPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER3)
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        multiLinkPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/multilink"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withBindGroupLayout(BBSUniforms.MULTI_LINK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        subtitlesPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/subtitles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withBindGroupLayout(BBSUniforms.SUBTITLE.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        imageOverlayPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/image_overlay"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withBindGroupLayout(BBSUniforms.IMAGE_OVERLAY.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineMaskPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_MASK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineGeometryPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_geometry"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.OUTLINE_GEOMETRY.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        outlineGeometryCapturePipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_geometry_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_geometry"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.OUTLINE_GEOMETRY.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        outlineTilesPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_tiles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_tiles"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineSeedPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_seed"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_seed"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineFloodPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_flood"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_flood"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineRangePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_range"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_range"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_FLAT_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineHorizontalPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER4)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        outlineCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_composite"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER7)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build());

        particleMaskPipeline = registerColorPipeline(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/particle_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/particle_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/particle_mask"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.PARTICLE_MASK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.PARTICLE).withPrimitiveTopology(VertexFormat.Mode.QUADS), fx, masks);

        pickerPreviewPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_preview"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, VertexFormat.builder(0)
                .addAttribute("Position", GpuFormat.RGB32_FLOAT)
                .addAttribute("UV0", GpuFormat.RG32_FLOAT)
                .addAttribute("Color", GpuFormat.RGBA8_UNORM)
                .addAttribute("UV1", GpuFormat.RG16_SINT)
                .build()).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        pickerBillboardPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        pickerBillboardNoShadingPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard_no_shading"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        flatImagePipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/flat_image"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build());

        flatColorPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/flat_color"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/flat_image"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withShaderDefine("BBS_FAINT")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build());

        pickerParticlesPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_particles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(VertexFormat.Mode.QUADS)
            .build());

        pickerModelsPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_models"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(VertexFormat.Mode.QUADS)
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
        return RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/" + name))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/text_soft"))
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER2)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, true))
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR).withPrimitiveTopology(VertexFormat.Mode.QUADS);
    }

    private static RenderPipeline registerColorPipeline(RenderPipeline.Builder builder, int fx, int masks)
    {
        return RenderPipelines.register(builder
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

    /** Resolves a pipeline's own compiled state without triggering Iris's shader-override redirect. */
    public static CompiledRenderPipeline getCompiledPipeline(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        if (BBSRendering.isIrisLoaded())
        {
            return IrisUtils.withoutShaderOverride(() -> RenderSystem.getCompiledPipelineNullable(pipeline));
        }

        return RenderSystem.getCompiledPipelineNullable(pipeline);
    }

    public static GlProgram getProgram(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        CompiledRenderPipeline compiled = getCompiledPipeline(pipeline);

        if (compiled instanceof FrontendRenderPipeline frontendPipeline
            && frontendPipeline.backendRenderPipeline() instanceof GlRenderPipeline shaderPipeline)
        {
            GlProgram program = shaderPipeline.program();

            if (program != null)
            {
                ProgramBindings.register(program, frontendPipeline);
                PIPELINES.put(program, pipeline);
            }

            return program;
        }

        return null;
    }

    /** Resolves a vanilla or custom pipeline through BBSRendering (respecting Iris immediate overrides). */
    public static GlProgram program(RenderPipeline pipeline)
    {
        GlProgram program = Programs.vanilla(BBSRendering.getImmediateProgram(pipeline));

        if (program != null && pipeline != null)
        {
            PIPELINES.put(program, pipeline);
        }

        return program;
    }

    public static Supplier<GlProgram> vanilla(RenderPipeline pipeline)
    {
        return () -> program(pipeline);
    }

    public static RenderPipeline pipelineOf(GlProgram program)
    {
        if (program == null)
        {
            return null;
        }

        RenderPipeline cached = PIPELINES.get(program);

        if (cached != null)
        {
            return cached;
        }

        /* The pack gives the one of the texts by its name, with no pipeline asked for it before */
        return BBSRendering.isIrisLoaded() && program == Programs.vanilla(IrisTextProgram.get()) ? RenderPipelines.TEXT : modelPipeline;
    }

    public static VertexFormat formatOf(GlProgram program)
    {
        RenderPipeline pipeline = program == null ? null : PIPELINES.get(program);

        return pipeline != null ? pipeline.getVertexFormat() : DefaultVertexFormat.ENTITY;
    }

    public static boolean isPositionTextureProgram(GlProgram program)
    {
        return program != null && formatOf(program) == DefaultVertexFormat.POSITION_TEX;
    }

    public static boolean hasUniform(GlProgram shader, String name)
    {
        return BBSUniforms.hasField(shader, name)
            || (shader != null && shader.getProgramId() > 0 && GL20.glGetUniformLocation(shader.getProgramId(), name) >= 0);
    }

    /**
     * The field a program of the mod reads the cut of an outline by the body from (see {@code bbs_body_mask.glsl}), or {@code null} when it reads none. The programs with the colour effects share
     * one block with both fields, so having the field does not say that the program reads it.
     */
    public static String bodyMaskUniform(GlProgram shader)
    {
        RenderPipeline pipeline = shader == null ? null : PIPELINES.get(shader);

        if (pipeline == null)
        {
            return null;
        }

        String name = switch (pipeline.getShaders().get(ShaderType.FRAGMENT).getPath())
        {
            case "core/model", "core/enchant_glint" -> "UseBodyMask";
            case "core/glow_capture", "core/surface_emission", "core/outline_geometry", "core/outline_mask" -> "UseMask";
            default -> null;
        };

        /* A shader pack may have put its own program in the place of the one of the pipeline */
        return name != null && hasUniform(shader, name) ? name : null;
    }

    public static void uniform(GlProgram shader, String name, float... values)
    {
        if (BBSUniforms.setFloat(shader, name, values))
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getProgramId(), name);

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

    public static void uniformInt(GlProgram shader, String name, int... values)
    {
        if (BBSUniforms.setInt(shader, name, values))
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getProgramId(), name);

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
                else if (values.length == 3)
                {
                    GL20.glUniform3i(location, values[0], values[1], values[2]);
                }
                else if (values.length == 4)
                {
                    GL20.glUniform4i(location, values[0], values[1], values[2], values[3]);
                }
            }
        });
    }

    public static void uniformMatrix3(GlProgram shader, String name, Matrix3f matrix)
    {
        if (matrix == null)
        {
            return;
        }

        if (BBSUniforms.setMatrix3(shader, name, matrix))
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getProgramId(), name);

            if (location >= 0)
            {
                try (MemoryStack memory = MemoryStack.stackPush())
                {
                    GL20.glUniformMatrix3fv(location, false, matrix.get(memory.mallocFloat(9)));
                }
            }
        });
    }

    public static void uniformMatrix4(GlProgram shader, String name, Matrix4f matrix)
    {
        if (matrix == null)
        {
            return;
        }

        if (BBSUniforms.setMatrix4(shader, name, matrix))
        {
            return;
        }

        withProgram(shader, program ->
        {
            int location = GL20.glGetUniformLocation(program.getProgramId(), name);

            if (location >= 0)
            {
                try (MemoryStack memory = MemoryStack.stackPush())
                {
                    GL20.glUniformMatrix4fv(location, false, matrix.get(memory.mallocFloat(16)));
                }
            }
        });
    }

    public static boolean hasUniform(GpuProgram shader, String name)
    {
        return hasUniform(Programs.vanilla(shader), name);
    }

    public static void uniform(GpuProgram shader, String name, float... values)
    {
        uniform(Programs.vanilla(shader), name, values);
    }

    public static void uniformInt(GpuProgram shader, String name, int... values)
    {
        uniformInt(Programs.vanilla(shader), name, values);
    }

    public static void uniformMatrix3(GpuProgram shader, String name, Matrix3f matrix)
    {
        uniformMatrix3(Programs.vanilla(shader), name, matrix);
    }

    public static void uniformMatrix4(GpuProgram shader, String name, Matrix4f matrix)
    {
        uniformMatrix4(Programs.vanilla(shader), name, matrix);
    }

    public static void withProgram(GpuProgram program, Consumer<GpuProgram> consumer)
    {
        withProgram(Programs.vanilla(program), (GlProgram shader) -> consumer.accept(program));
    }

    public static RenderPipeline getSoftArmorGlintPipeline()
    {
        return SOFT_ARMOR_GLINT;
    }

    public static GlProgram getPovHandDepth()
    {
        return getProgram(povHandDepthPipeline);
    }

    public static GlProgram getSoftArmorGlint()
    {
        return getProgram(SOFT_ARMOR_GLINT);
    }

    public static GlProgram getEnchantGlint()
    {
        return getProgram(enchantGlintPipeline);
    }

    public static GlProgram getModel()
    {
        return getProgram(modelPipeline);
    }

    public static GlProgram getModelCapture()
    {
        return getProgram(modelCapturePipeline);
    }

    public static RenderPipeline getModelCapturePipeline()
    {
        return modelCapturePipeline;
    }

    public static GlProgram getTextModel()
    {
        return getProgram(textModelPipeline);
    }

    public static GlProgram getTextEmission()
    {
        return getProgram(textEmissionPipeline);
    }

    public static GlProgram getTextGlowCapture()
    {
        return getProgram(textGlowCapturePipeline);
    }

    public static GlProgram getColorEffects()
    {
        return getProgram(colorEffectsPipeline);
    }

    public static GlProgram getGlowCapture()
    {
        return getProgram(glowCapturePipeline);
    }

    public static GlProgram getGlowVisibility()
    {
        return getProgram(glowVisibilityPipeline);
    }

    public static GlProgram getGlowBlur()
    {
        return getProgram(glowBlurPipeline);
    }

    public static GlProgram getGlowComposite()
    {
        return getProgram(glowCompositePipeline);
    }

    public static GlProgram getSurfaceEmission(boolean darkening)
    {
        return getProgram(darkening ? surfaceDarkeningPipeline : surfaceEmissionPipeline);
    }

    public static GlProgram getMultiLink()
    {
        return getProgram(multiLinkPipeline);
    }

    public static GlProgram getMultilinkProgram()
    {
        return getMultiLink();
    }

    public static GlProgram getSubtitles()
    {
        return getProgram(subtitlesPipeline);
    }

    public static GlProgram getSubtitlesProgram()
    {
        return getSubtitles();
    }

    public static GlProgram getImageOverlay()
    {
        return getProgram(imageOverlayPipeline);
    }

    public static GlProgram getImageOverlayProgram()
    {
        return getImageOverlay();
    }

    public static GlProgram getOutlineMask()
    {
        return getProgram(outlineMaskPipeline);
    }

    public static GlProgram getOutlineGeometry()
    {
        return getProgram(outlineGeometryPipeline);
    }

    public static GlProgram getOutlineGeometryCapture()
    {
        return getProgram(outlineGeometryCapturePipeline);
    }

    public static GlProgram getOutlineTiles()
    {
        return getProgram(outlineTilesPipeline);
    }

    public static GlProgram getOutlineSeed()
    {
        return getProgram(outlineSeedPipeline);
    }

    public static GlProgram getOutlineFlood()
    {
        return getProgram(outlineFloodPipeline);
    }

    public static GlProgram getOutlineRange()
    {
        return getProgram(outlineRangePipeline);
    }

    public static GlProgram getOutlineHorizontal()
    {
        return getProgram(outlineHorizontalPipeline);
    }

    public static GlProgram getOutlineComposite()
    {
        return getProgram(outlineCompositePipeline);
    }

    /** An image with no light, as {@code position_tex_color} of the game, that can have the holes of a dissolve. */
    public static GlProgram getFlatImage()
    {
        return getProgram(flatImagePipeline);
    }

    /** The one of an image, but the faintest color is seen too. */
    public static GlProgram getFlatColor()
    {
        return getProgram(flatColorPipeline);
    }

    public static GlProgram getParticleMaskProgram()
    {
        return getProgram(particleMaskPipeline);
    }

    public static GlProgram getPickerPreviewProgram()
    {
        return getProgram(pickerPreviewPipeline);
    }

    public static GlProgram getPickerBillboardProgram()
    {
        return getProgram(pickerBillboardPipeline);
    }

    public static GlProgram getPickerBillboardNoShadingProgram()
    {
        return getProgram(pickerBillboardNoShadingPipeline);
    }

    public static GlProgram getPickerParticlesProgram()
    {
        return getProgram(pickerParticlesPipeline);
    }

    public static GlProgram getPickerModelsProgram()
    {
        return getProgram(pickerModelsPipeline);
    }

    /** Sharp-bilinear UI shader for icons/textures at fractional GUI scales. */
    public static GlProgram getUiSharpBilinear()
    {
        return getProgram(uiSharpBilinearPipeline);
    }

    /** Sharp-bilinear text shader for vanilla bitmap glyphs at fractional GUI scales. */
    public static GlProgram getUiTextSharp()
    {
        return getProgram(uiTextSharpPipeline);
    }

    public static RenderType getColorEffectsLayer()
    {
        if (colorEffectsLayer == null)
        {
            colorEffectsLayer = RenderType.create(BBSMod.MOD_ID + "_color_effects",
                RenderSetup.builder(colorEffectsPipeline).createRenderSetup());
        }

        return colorEffectsLayer;

    }

    public static RenderType getOutlineHorizontalLayer()
    {
        if (outlineHorizontalLayer == null)
        {
            outlineHorizontalLayer = RenderType.create(BBSMod.MOD_ID + "_outline_horizontal",
                RenderSetup.builder(outlineHorizontalPipeline).createRenderSetup());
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

    public static void withProgram(GlProgram program, Consumer<GlProgram> consumer)
    {
        if (program == null || program.getProgramId() <= 0)
        {
            return;
        }

        int previousProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);

        try
        {
            GL20.glUseProgram(program.getProgramId());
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

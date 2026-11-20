package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.PipelineSnippets;
import mchorse.bbs_mod.graphics.ProgramBindings;
import mchorse.bbs_mod.graphics.RenderPipelineUtils;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.graphics.uniform.BBSUniforms;

import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import com.mojang.renderpearl.backend.opengl.GlProgram;
import com.mojang.renderpearl.backend.opengl.GlRenderPipeline;
import com.mojang.renderpearl.frontend.FrontendRenderPipeline;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BBSShaders
{
    private static final RenderPipeline SOFT_ARMOR_GLINT = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/soft_armor_glint"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1)
        .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
        .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
        .withDepthStencilState(new DepthStencilState(DepthConvention.CLOSER_OR_EQUAL_OP, false))
        .withCull(false)
        .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
        .build());

    private static final RenderPipeline MODEL_CAPTURE = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model_capture"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
        .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
        .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
        .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
        .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
        .withShaderDefine("BBS_NO_DIFFUSE")
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
        .build());

    public static final List<Runnable> LOADERS = new ArrayList<>();

    public static RenderPipeline glowCapturePipeline;
    public static RenderPipeline glowVisibilityPipeline;
    public static RenderPipeline glowBlurPipeline;
    public static RenderPipeline glowCompositePipeline;
    public static RenderPipeline surfaceEmissionPipeline;
    public static RenderPipeline surfaceDarkeningPipeline;

    public static RenderPipeline modelPipeline;
    public static RenderPipeline colorEffectsPipeline;
    public static RenderPipeline multiLinkPipeline;
    public static RenderPipeline subtitlesPipeline;
    public static RenderPipeline imageOverlayPipeline;
    public static RenderPipeline outlineMaskPipeline;
    public static RenderPipeline outlineHorizontalPipeline;
    public static RenderPipeline outlineCompositePipeline;
    public static RenderPipeline povHandDepthPipeline;

    public static RenderPipeline pickerPreviewPipeline;
    public static RenderPipeline pickerBillboardPipeline;
    public static RenderPipeline pickerBillboardNoShadingPipeline;
    public static RenderPipeline pickerParticlesPipeline;
    public static RenderPipeline pickerModelsPipeline;

    static
    {
        setup();
    }

    public static void setup()
    {
        modelPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        povHandDepthPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/pov_hand_depth"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/pov_hand_depth"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        colorEffectsPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/color_effects"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/color_effects"))
            .withBindGroupLayout(BBSUniforms.COLOR_EFFECTS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowCapturePipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowVisibilityPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_visibility"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_visibility"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowBlurPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_blur"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_blur"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        glowCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_composite"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        surfaceEmissionPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        surfaceDarkeningPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_FOG_LIGHT_DIR)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withBindGroupLayout(BBSUniforms.MODEL.getLayout())
            .withBindGroupLayout(BBSUniforms.COLOR_MASK.getLayout())
            .withBindGroupLayout(BBSUniforms.PAINT.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        multiLinkPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/multilink"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withBindGroupLayout(BBSUniforms.MULTI_LINK.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_SAMPLER3)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        subtitlesPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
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

        imageOverlayPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/image_overlay"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withBindGroupLayout(BBSUniforms.IMAGE_OVERLAY.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineMaskPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withBindGroupLayout(BBSUniforms.OUTLINE_MASK.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineHorizontalPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER1_SAMPLER2)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        outlineCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_composite"))
            .withBindGroupLayout(BBSUniforms.SCREEN_PASS.getLayout())
            .withBindGroupLayout(PipelineSnippets.SAMPLER0_TO_SAMPLER4)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build());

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
                .build()).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        pickerBillboardPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        pickerBillboardNoShadingPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard_no_shading"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        pickerParticlesPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_particles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        pickerModelsPipeline = RenderPipelines.register(RenderPipeline.builder(PipelineSnippets.MATRICES_PROJECTION)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_models"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withBindGroupLayout(BBSUniforms.PICKER.getLayout())
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY).withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build());

        for (Runnable runnable : LOADERS)
        {
            runnable.run();
        }
    }

    public static GlProgram getProgram(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        CompiledRenderPipeline compiled = RenderSystem.getCompiledPipelineNullable(pipeline);

        if (compiled instanceof FrontendRenderPipeline frontendPipeline
            && frontendPipeline.backendRenderPipeline() instanceof GlRenderPipeline shaderPipeline)
        {
            ProgramBindings.register(shaderPipeline.program(), frontendPipeline);

            return shaderPipeline.program();
        }

        return null;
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

    public static GlProgram getModel()
    {
        return getProgram(modelPipeline);
    }

    public static GlProgram getModelCapture()
    {
        return getProgram(MODEL_CAPTURE);
    }

    public static RenderPipeline getModelCapturePipeline()
    {
        return MODEL_CAPTURE;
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

    public static GlProgram getSubtitles()
    {
        return getProgram(subtitlesPipeline);
    }

    public static GlProgram getImageOverlay()
    {
        return getProgram(imageOverlayPipeline);
    }

    public static GlProgram getOutlineMask()
    {
        return getProgram(outlineMaskPipeline);
    }

    public static GlProgram getOutlineHorizontal()
    {
        return getProgram(outlineHorizontalPipeline);
    }

    public static GlProgram getOutlineComposite()
    {
        return getProgram(outlineCompositePipeline);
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

    private static RenderType colorEffectsLayer;
    private static RenderType outlineHorizontalLayer;
    private static RenderType outlineCompositeLayer;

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

package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.FormUtilsClient;

import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.opengl.GlProgram;
import com.mojang.blaze3d.opengl.GlRenderPipeline;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BBSShaders
{
    private static final RenderPipeline SOFT_ARMOR_GLINT = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET, RenderPipelines.GLOBALS_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/soft_armor_glint"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/soft_armor_glint"))
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
        .withDepthStencilState(new DepthStencilState(CompareOp.LESS_THAN_OR_EQUAL, false))
        .withCull(false)
        .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
        .build());

    private static final RenderPipeline MODEL_CAPTURE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
        .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model_capture"))
        .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
        .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
        .withShaderDefine("BBS_NO_DIFFUSE")
        .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withSampler("Sampler2")
        .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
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
        modelPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/model"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        povHandDepthPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/pov_hand_depth"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/pov_hand_depth"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        colorEffectsPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/color_effects"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/color_effects"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        glowCapturePipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_capture"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        glowVisibilityPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_visibility"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_visibility"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        glowBlurPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_blur"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_blur"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        glowCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/glow_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/glow_composite"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        surfaceEmissionPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        surfaceDarkeningPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        multiLinkPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/multilink"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/multilink"))
            .withSampler("Sampler0")
            .withSampler("Sampler3")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .build());

        subtitlesPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/subtitles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/subtitles"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .withUniform("SubtitleParameters", UniformType.UNIFORM_BUFFER)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        imageOverlayPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/image_overlay"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/image_overlay"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_COLOR, VertexFormat.Mode.QUADS)
            .build());

        outlineMaskPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_mask"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_mask"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        outlineHorizontalPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .build());

        outlineCompositePipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/outline_composite"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/outline_composite"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withSampler("Sampler3")
            .withSampler("Sampler4")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX, VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .build());

        pickerPreviewPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_preview"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_preview"))
            .withSampler("Sampler0")
            .withVertexFormat(VertexFormat.builder().add("Position", VertexFormatElement.POSITION).add("UV0", VertexFormatElement.UV0).add("Color", VertexFormatElement.COLOR).add("UV1", VertexFormatElement.UV1).build(), VertexFormat.Mode.QUADS)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.ALWAYS_PASS, false))
            .withCull(false)
            .build());

        pickerBillboardPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
            .build());

        pickerBillboardNoShadingPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_billboard_no_shading"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_billboard_no_shading"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_TEX_LIGHTMAP_COLOR, VertexFormat.Mode.QUADS)
            .build());

        pickerParticlesPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_particles"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_particles"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS)
            .build());

        pickerModelsPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.MATRICES_PROJECTION_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "pipeline/picker_models"))
            .withVertexShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withFragmentShader(Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "core/picker_models"))
            .withSampler("Sampler0")
            .withVertexFormat(DefaultVertexFormat.ENTITY, VertexFormat.Mode.QUADS)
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

        CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(pipeline);

        if (compiled instanceof GlRenderPipeline shaderPipeline)
        {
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

    public static void uniform(GlProgram shader, String name, float... values)
    {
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
            else if (values.length == 4)
            {
                GL20.glUniform4f(location, values[0], values[1], values[2], values[3]);
            }
        });
    }

    public static void uniformInt(GlProgram shader, String name, int value)
    {
        withProgram(shader, program -> GL20.glUniform1i(GL20.glGetUniformLocation(program.getProgramId(), name), value));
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
            outlineCompositeLayer = RenderType.create(BBSMod.MOD_ID + "_outline_composite",
                RenderSetup.builder(outlineCompositePipeline).sortOnUpload().createRenderSetup());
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

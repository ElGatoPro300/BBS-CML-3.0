package mchorse.bbs_mod.client;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.forms.FormUtilsClient;

import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.CompiledRenderPipeline;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL20;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class BBSShaders
{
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

    private static final RenderPipeline MODEL_CAPTURE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
        .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/model_capture"))
        .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
        .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
        .withShaderDefine("BBS_NO_DIFFUSE")
        .withBlend(BlendFunction.TRANSLUCENT)
        .withSampler("Sampler0")
        .withSampler("Sampler1")
        .withSampler("Sampler2")
        .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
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
        modelPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/model"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/model"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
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

        glowCapturePipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/glow_capture"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/glow_capture"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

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

        surfaceEmissionPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/surface_emission"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        surfaceDarkeningPipeline = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_PROJECTION_FOG_LIGHTING_SNIPPET)
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/surface_darkening"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/surface_emission"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
            .withShaderDefine("BBS_SURFACE_DARKENING")
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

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
            .withVertexFormat(VertexFormats.POSITION_COLOR_TEXTURE_OVERLAY_LIGHT_NORMAL, VertexFormat.DrawMode.QUADS)
            .build());

        outlineHorizontalPipeline = RenderPipelines.register(RenderPipeline.builder()
            .withLocation(Identifier.of(BBSMod.MOD_ID, "pipeline/outline_horizontal"))
            .withVertexShader(Identifier.of(BBSMod.MOD_ID, "core/outline_screen"))
            .withFragmentShader(Identifier.of(BBSMod.MOD_ID, "core/outline_horizontal"))
            .withSampler("Sampler0")
            .withSampler("Sampler1")
            .withSampler("Sampler2")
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
            .withVertexFormat(VertexFormats.POSITION_TEXTURE, VertexFormat.DrawMode.QUADS)
            .withBlend(BlendFunction.TRANSLUCENT)
            .build());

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

    public static ShaderProgram getProgram(RenderPipeline pipeline)
    {
        if (pipeline == null)
        {
            return null;
        }

        CompiledRenderPipeline compiled = RenderSystem.getDevice().precompilePipeline(pipeline);

        if (compiled instanceof CompiledShaderPipeline shaderPipeline)
        {
            return shaderPipeline.program();
        }

        return null;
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

    public static ShaderProgram getModel()
    {
        return getProgram(modelPipeline);
    }

    public static ShaderProgram getModelCapture()
    {
        return getProgram(MODEL_CAPTURE);
    }

    public static RenderPipeline getModelCapturePipeline()
    {
        return MODEL_CAPTURE;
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
            else if (values.length == 4)
            {
                GL20.glUniform4f(location, values[0], values[1], values[2], values[3]);
            }
        });
    }

    public static void uniformInt(ShaderProgram shader, String name, int value)
    {
        withProgram(shader, program -> GL20.glUniform1i(GL20.glGetUniformLocation(program.getGlRef(), name), value));
    }

    public static ShaderProgram getMultiLink()
    {
        return getProgram(multiLinkPipeline);
    }

    public static ShaderProgram getSubtitles()
    {
        return getProgram(subtitlesPipeline);
    }

    public static ShaderProgram getImageOverlay()
    {
        return getProgram(imageOverlayPipeline);
    }

    public static ShaderProgram getOutlineMask()
    {
        return getProgram(outlineMaskPipeline);
    }

    public static ShaderProgram getOutlineHorizontal()
    {
        return getProgram(outlineHorizontalPipeline);
    }

    public static ShaderProgram getOutlineComposite()
    {
        return getProgram(outlineCompositePipeline);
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

    private static RenderLayer colorEffectsLayer;
    private static RenderLayer outlineHorizontalLayer;
    private static RenderLayer outlineCompositeLayer;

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

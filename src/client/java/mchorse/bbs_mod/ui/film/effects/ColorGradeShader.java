package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Unified single-pass Color Grading & Film Finish shader:
 * Exposure, White Balance, Lift/Gamma/Gain, Brightness/Contrast, Saturation/Vibrance, Hue,
 * Levels, 2-Color Gradient Colorize, Vignette, Film Grain, Vintage/Dust, and Light Leak.
 */
public class ColorGradeShader
{
    private static final List<String> ACTIVE_KEYS = List.of(
        EffectsClip.GRADE_EXPOSURE, EffectsClip.GRADE_BRIGHTNESS, EffectsClip.GRADE_CONTRAST,
        EffectsClip.GRADE_SATURATION, EffectsClip.GRADE_VIBRANCE, EffectsClip.GRADE_HUE,
        EffectsClip.GRADE_INVERT, EffectsClip.GRADE_FILM, EffectsClip.GRADE_TEMPERATURE, EffectsClip.GRADE_TINT, EffectsClip.GRADE_LEVELS_BLACK,
        EffectsClip.GRADIENT_STRENGTH, EffectsClip.VIGNETTE_STRENGTH, EffectsClip.GRAIN_STRENGTH,
        EffectsClip.VINTAGE_STRENGTH, EffectsClip.VINTAGE_DUST, EffectsClip.LIGHT_LEAK_STRENGTH
    );

    private static final List<String> WHEEL_KEYS = List.of(
        EffectsClip.GRADE_LIFT, EffectsClip.GRADE_GAMMA, EffectsClip.GRADE_GAIN
    );

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private int uSampler;
    private int uAspect;
    private int uTime;
    private int uExposure;
    private int uFilmCurve;
    private int uBrightness;
    private int uContrast;
    private int uSaturation;
    private int uVibrance;
    private int uHue;
    private int uInvert;
    private int uWhiteBalance;
    private int uLevels;
    private int uLift;
    private int uGamma;
    private int uGain;
    private int uGradientStrength;
    private int uGradientColorA;
    private int uGradientColorB;
    private int uGradientAngle;
    private int uVignette;
    private int uVigColor;
    private int uGrain;
    private int uFilmFinish;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "color_grade.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uTime = GL20.glGetUniformLocation(this.program, "u_time");
        this.uExposure = GL20.glGetUniformLocation(this.program, "u_exposure");
        this.uFilmCurve = GL20.glGetUniformLocation(this.program, "u_filmCurve");
        this.uBrightness = GL20.glGetUniformLocation(this.program, "u_brightness");
        this.uContrast = GL20.glGetUniformLocation(this.program, "u_contrast");
        this.uSaturation = GL20.glGetUniformLocation(this.program, "u_saturation");
        this.uVibrance = GL20.glGetUniformLocation(this.program, "u_vibrance");
        this.uHue = GL20.glGetUniformLocation(this.program, "u_hue");
        this.uInvert = GL20.glGetUniformLocation(this.program, "u_invert");
        this.uWhiteBalance = GL20.glGetUniformLocation(this.program, "u_whiteBalance");
        this.uLevels = GL20.glGetUniformLocation(this.program, "u_levels");
        this.uLift = GL20.glGetUniformLocation(this.program, "u_lift");
        this.uGamma = GL20.glGetUniformLocation(this.program, "u_gamma");
        this.uGain = GL20.glGetUniformLocation(this.program, "u_gain");
        this.uGradientStrength = GL20.glGetUniformLocation(this.program, "u_gradientStrength");
        this.uGradientColorA = GL20.glGetUniformLocation(this.program, "u_gradientColorA");
        this.uGradientColorB = GL20.glGetUniformLocation(this.program, "u_gradientColorB");
        this.uGradientAngle = GL20.glGetUniformLocation(this.program, "u_gradientAngle");
        this.uVignette = GL20.glGetUniformLocation(this.program, "u_vignette");
        this.uVigColor = GL20.glGetUniformLocation(this.program, "u_vigColor");
        this.uGrain = GL20.glGetUniformLocation(this.program, "u_grain");
        this.uFilmFinish = GL20.glGetUniformLocation(this.program, "u_filmFinish");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    private boolean isActive(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values != null)
        {
            for (String id : ACTIVE_KEYS)
            {
                if (Math.abs(values.getOrDefault(id, 0D)) > 0.000001D)
                {
                    return true;
                }
            }

            if (Math.abs(values.getOrDefault(EffectsClip.GRADE_LEVELS_WHITE, 1D) - 1D) > 0.000001D
                || Math.abs(values.getOrDefault(EffectsClip.GRADE_LEVELS_GAMMA, 1D) - 1D) > 0.000001D)
            {
                return true;
            }
        }

        if (colorValues != null)
        {
            for (String id : WHEEL_KEYS)
            {
                if ((colorValues.getOrDefault(id, 0) & 0xFFFFFF) != 0)
                {
                    return true;
                }
            }
        }

        return false;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, Supplier<Texture> screenCapture)
    {
        if ((values == null || values.isEmpty()) && (colorValues == null || colorValues.isEmpty()))
        {
            return false;
        }

        if (!this.isActive(values, colorValues))
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Map<String, Double> v = values == null ? Map.of() : values;
        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
        int fbW = Math.max(1, fb.textureWidth);
        int fbH = Math.max(1, fb.textureHeight);

        Texture screenTex = screenCapture.get();

        GlStateManager._glUseProgram(this.program);

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        screenTex.bind();
        GL20.glUniform1i(this.uSampler, 0);

        float time = v.getOrDefault("effects.time", 0D).floatValue();
        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);
        GL20.glUniform1f(this.uTime, time);

        GL20.glUniform1f(this.uExposure, v.getOrDefault(EffectsClip.GRADE_EXPOSURE, 0D).floatValue());
        GL20.glUniform2f(this.uFilmCurve,
            v.getOrDefault(EffectsClip.GRADE_FILM, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_FILM_CURVE, 0D).floatValue());
        GL20.glUniform1f(this.uBrightness, v.getOrDefault(EffectsClip.GRADE_BRIGHTNESS, 0D).floatValue());
        GL20.glUniform1f(this.uContrast, v.getOrDefault(EffectsClip.GRADE_CONTRAST, 0D).floatValue());
        GL20.glUniform1f(this.uSaturation, v.getOrDefault(EffectsClip.GRADE_SATURATION, 0D).floatValue());
        GL20.glUniform1f(this.uVibrance, v.getOrDefault(EffectsClip.GRADE_VIBRANCE, 0D).floatValue());
        GL20.glUniform1f(this.uHue, v.getOrDefault(EffectsClip.GRADE_HUE, 0D).floatValue());
        GL20.glUniform1f(this.uInvert, v.getOrDefault(EffectsClip.GRADE_INVERT, 0D).floatValue());

        GL20.glUniform2f(this.uWhiteBalance,
            v.getOrDefault(EffectsClip.GRADE_TEMPERATURE, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_TINT, 0D).floatValue());
        GL20.glUniform3f(this.uLevels,
            v.getOrDefault(EffectsClip.GRADE_LEVELS_BLACK, 0D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_LEVELS_WHITE, 1D).floatValue(),
            v.getOrDefault(EffectsClip.GRADE_LEVELS_GAMMA, 1D).floatValue());

        PostProcessShaderHelper.uploadColorUniform(this.uLift, colorValues, EffectsClip.GRADE_LIFT, 0x00000000);
        PostProcessShaderHelper.uploadColorUniform(this.uGamma, colorValues, EffectsClip.GRADE_GAMMA, 0x00000000);
        PostProcessShaderHelper.uploadColorUniform(this.uGain, colorValues, EffectsClip.GRADE_GAIN, 0x00000000);

        GL20.glUniform1f(this.uGradientStrength, v.getOrDefault(EffectsClip.GRADIENT_STRENGTH, 0D).floatValue());
        PostProcessShaderHelper.uploadColorUniform(this.uGradientColorA, colorValues, EffectsClip.GRADIENT_COLOR_A, 0xFF1A4B8C);
        PostProcessShaderHelper.uploadColorUniform(this.uGradientColorB, colorValues, EffectsClip.GRADIENT_COLOR_B, 0xFFFF8A3D);
        GL20.glUniform1f(this.uGradientAngle, v.getOrDefault(EffectsClip.GRADIENT_ANGLE, 0D).floatValue());

        GL20.glUniform2f(this.uVignette,
            v.getOrDefault(EffectsClip.VIGNETTE_STRENGTH, 0D).floatValue(),
            v.getOrDefault(EffectsClip.VIGNETTE_SMOOTHNESS, 0.5D).floatValue());
        PostProcessShaderHelper.uploadColorUniform(this.uVigColor, colorValues, EffectsClip.VIGNETTE_COLOR, 0xFF000000);

        float grainSeed = (float) ((Math.sin(time * 123.45D + v.getOrDefault("effects.seed", 0D) * 17.31D) * 43758.5453D) % 1D);
        GL20.glUniform3f(this.uGrain,
            v.getOrDefault(EffectsClip.GRAIN_STRENGTH, 0D).floatValue(),
            Math.max(1F, v.getOrDefault(EffectsClip.GRAIN_SIZE, 1D).floatValue()),
            grainSeed);

        GL20.glUniform3f(this.uFilmFinish,
            v.getOrDefault(EffectsClip.VINTAGE_STRENGTH, 0D).floatValue(),
            v.getOrDefault(EffectsClip.VINTAGE_DUST, 0D).floatValue(),
            v.getOrDefault(EffectsClip.LIGHT_LEAK_STRENGTH, 0D).floatValue());

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, screenTex);

        return true;
    }

    public void delete()
    {
        if (this.program != 0)
        {
            GL20.glDeleteProgram(this.program);
        }
        if (this.vao != 0)
        {
            GL30.glDeleteVertexArrays(this.vao);
        }
        if (this.vbo != 0)
        {
            GL15.glDeleteBuffers(this.vbo);
        }

        this.program = this.vao = this.vbo = 0;
        this.initialized = this.failed = false;
    }
}

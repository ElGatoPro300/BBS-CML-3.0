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

import java.util.Map;

/**
 * Dedicated post-processing pass for photographic Color Grading (Exposure, White Balance,
 * Vibrance, Levels) and W3C 2-Color Gradient Colorize.
 */
public class ColorGradeProShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;
    private Texture tempTex;

    private int uSampler;
    private int uAspect;
    private int uExposure;
    private int uVibrance;
    private int uTemperature;
    private int uTint;
    private int uLevelsBlack;
    private int uLevelsWhite;
    private int uLevelsGamma;
    private int uGradientStrength;
    private int uGradientColorA;
    private int uGradientColorB;
    private int uGradientAngle;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "color_grade_pro.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uExposure = GL20.glGetUniformLocation(this.program, "u_exposure");
        this.uVibrance = GL20.glGetUniformLocation(this.program, "u_vibrance");
        this.uTemperature = GL20.glGetUniformLocation(this.program, "u_temperature");
        this.uTint = GL20.glGetUniformLocation(this.program, "u_tint");
        this.uLevelsBlack = GL20.glGetUniformLocation(this.program, "u_levelsBlack");
        this.uLevelsWhite = GL20.glGetUniformLocation(this.program, "u_levelsWhite");
        this.uLevelsGamma = GL20.glGetUniformLocation(this.program, "u_levelsGamma");
        this.uGradientStrength = GL20.glGetUniformLocation(this.program, "u_gradientStrength");
        this.uGradientColorA = GL20.glGetUniformLocation(this.program, "u_gradientColorA");
        this.uGradientColorB = GL20.glGetUniformLocation(this.program, "u_gradientColorB");
        this.uGradientAngle = GL20.glGetUniformLocation(this.program, "u_gradientAngle");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues)
    {
        if (values == null || values.isEmpty())
        {
            return false;
        }

        float exposure = values.getOrDefault(EffectsClip.GRADE_EXPOSURE, 0D).floatValue();
        float vibrance = values.getOrDefault(EffectsClip.GRADE_VIBRANCE, 0D).floatValue();
        float temperature = values.getOrDefault(EffectsClip.GRADE_TEMPERATURE, 0D).floatValue();
        float tint = values.getOrDefault(EffectsClip.GRADE_TINT, 0D).floatValue();
        float levelsBlack = values.getOrDefault(EffectsClip.GRADE_LEVELS_BLACK, 0D).floatValue();
        float levelsWhite = values.getOrDefault(EffectsClip.GRADE_LEVELS_WHITE, 1D).floatValue();
        float levelsGamma = values.getOrDefault(EffectsClip.GRADE_LEVELS_GAMMA, 1D).floatValue();
        float gradientStrength = values.getOrDefault(EffectsClip.GRADIENT_STRENGTH, 0D).floatValue();

        boolean active = Math.abs(exposure) > 0.0001F
            || Math.abs(vibrance) > 0.0001F
            || Math.abs(temperature) > 0.0001F
            || Math.abs(tint) > 0.0001F
            || levelsBlack > 0.0001F
            || Math.abs(levelsWhite - 1F) > 0.0001F
            || Math.abs(levelsGamma - 1F) > 0.0001F
            || gradientStrength > 0.0001F;

        if (!active)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        int fbW = Math.max(1, fb.textureWidth);
        int fbH = Math.max(1, fb.textureHeight);

        this.tempTex = PostProcessShaderHelper.captureFramebuffer(fb, this.tempTex);

        GlStateManager._glUseProgram(this.program);

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        this.tempTex.bind();
        GL20.glUniform1i(this.uSampler, 0);

        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);
        GL20.glUniform1f(this.uExposure, exposure);
        GL20.glUniform1f(this.uVibrance, vibrance);
        GL20.glUniform1f(this.uTemperature, temperature);
        GL20.glUniform1f(this.uTint, tint);
        GL20.glUniform1f(this.uLevelsBlack, levelsBlack);
        GL20.glUniform1f(this.uLevelsWhite, levelsWhite);
        GL20.glUniform1f(this.uLevelsGamma, levelsGamma);

        GL20.glUniform1f(this.uGradientStrength, gradientStrength);
        PostProcessShaderHelper.uploadColorUniform(this.uGradientColorA, colorValues, EffectsClip.GRADIENT_COLOR_A, 0xFF1A4B8C);
        PostProcessShaderHelper.uploadColorUniform(this.uGradientColorB, colorValues, EffectsClip.GRADIENT_COLOR_B, 0xFFFF8A3D);
        GL20.glUniform1f(this.uGradientAngle, values.getOrDefault(EffectsClip.GRADIENT_ANGLE, 0D).floatValue());

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, this.tempTex);

        return true;
    }

    public void delete()
    {
        if (this.tempTex != null)
        {
            this.tempTex.delete();
            this.tempTex = null;
        }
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

package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Dedicated post-processing pass for optical & UV distortion effects:
 * Lens Distortion/Sharpen, Spectral Chromatic Aberration, Radial Blur, VHS, Rain, and Heat.
 */
public class OpticalDistortionShader
{
    private static final List<String> ACTIVE_KEYS = List.of(
        EffectsClip.ABERRATION_STRENGTH, EffectsClip.LENS_DISTORTION, EffectsClip.LENS_SHARPEN,
        EffectsClip.VHS_STRENGTH, EffectsClip.BLUR_RADIAL, EffectsClip.RAIN_STRENGTH, EffectsClip.HEAT_STRENGTH
    );

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private int uSampler;
    private int uTime;
    private int uLensDistortion;
    private int uLensRadiusX;
    private int uLensRadiusY;
    private int uLensHardness;
    private int uLensSharpen;
    private int uAberration;
    private int uAberrationAngle;
    private int uAberrationDirectional;
    private int uAberrationRadius;
    private int uAberrationHardness;
    private int uAberrationBalance;
    private int uAberrationCenter;
    private int uAberrationGreen;
    private int uAberrationSpectrum;
    private int uVhs;
    private int uRadialBlur;
    private int uRain;
    private int uHeatStrength;
    private int uHeatSpeed;
    private int uHeatScale;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "optical_distortion.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uTime = GL20.glGetUniformLocation(this.program, "u_time");
        this.uLensDistortion = GL20.glGetUniformLocation(this.program, "u_lensDistortion");
        this.uLensRadiusX = GL20.glGetUniformLocation(this.program, "u_lensRadiusX");
        this.uLensRadiusY = GL20.glGetUniformLocation(this.program, "u_lensRadiusY");
        this.uLensHardness = GL20.glGetUniformLocation(this.program, "u_lensHardness");
        this.uLensSharpen = GL20.glGetUniformLocation(this.program, "u_lensSharpen");
        this.uAberration = GL20.glGetUniformLocation(this.program, "u_aberration");
        this.uAberrationAngle = GL20.glGetUniformLocation(this.program, "u_aberrationAngle");
        this.uAberrationDirectional = GL20.glGetUniformLocation(this.program, "u_aberrationDirectional");
        this.uAberrationRadius = GL20.glGetUniformLocation(this.program, "u_aberrationRadius");
        this.uAberrationHardness = GL20.glGetUniformLocation(this.program, "u_aberrationHardness");
        this.uAberrationBalance = GL20.glGetUniformLocation(this.program, "u_aberrationBalance");
        this.uAberrationCenter = GL20.glGetUniformLocation(this.program, "u_aberrationCenter");
        this.uAberrationGreen = GL20.glGetUniformLocation(this.program, "u_aberrationGreen");
        this.uAberrationSpectrum = GL20.glGetUniformLocation(this.program, "u_aberrationSpectrum");
        this.uVhs = GL20.glGetUniformLocation(this.program, "u_vhs");
        this.uRadialBlur = GL20.glGetUniformLocation(this.program, "u_radialBlur");
        this.uRain = GL20.glGetUniformLocation(this.program, "u_rain");
        this.uHeatStrength = GL20.glGetUniformLocation(this.program, "u_heatStrength");
        this.uHeatSpeed = GL20.glGetUniformLocation(this.program, "u_heatSpeed");
        this.uHeatScale = GL20.glGetUniformLocation(this.program, "u_heatScale");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    public boolean apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty())
        {
            return false;
        }

        boolean active = false;

        for (String id : ACTIVE_KEYS)
        {
            if (Math.abs(values.getOrDefault(id, 0D)) > 0.000001D)
            {
                active = true;
                break;
            }
        }

        if (!active)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Texture screenTex = screenCapture.get();

        GlStateManager._glUseProgram(this.program);

        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        screenTex.bind();
        GL20.glUniform1i(this.uSampler, 0);
        GL20.glUniform1f(this.uTime, values.getOrDefault("effects.time", 0D).floatValue());

        GL20.glUniform1f(this.uLensDistortion, values.getOrDefault(EffectsClip.LENS_DISTORTION, 0D).floatValue());
        GL20.glUniform1f(this.uLensRadiusX, values.getOrDefault(EffectsClip.LENS_RADIUS_X, 1D).floatValue());
        GL20.glUniform1f(this.uLensRadiusY, values.getOrDefault(EffectsClip.LENS_RADIUS_Y, 1D).floatValue());
        GL20.glUniform1f(this.uLensHardness, values.getOrDefault(EffectsClip.LENS_HARDNESS, 1D).floatValue());
        GL20.glUniform1f(this.uLensSharpen, values.getOrDefault(EffectsClip.LENS_SHARPEN, 0D).floatValue());

        GL20.glUniform1f(this.uAberration, values.getOrDefault(EffectsClip.ABERRATION_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uAberrationAngle, values.getOrDefault(EffectsClip.ABERRATION_ANGLE, 0D).floatValue());
        GL20.glUniform1f(this.uAberrationDirectional, values.getOrDefault(EffectsClip.ABERRATION_DIRECTIONAL, 0D).floatValue());
        GL20.glUniform1f(this.uAberrationRadius, values.getOrDefault(EffectsClip.ABERRATION_RADIUS, 1D).floatValue());
        GL20.glUniform1f(this.uAberrationHardness, values.getOrDefault(EffectsClip.ABERRATION_HARDNESS, 1D).floatValue());
        GL20.glUniform1f(this.uAberrationBalance, values.getOrDefault(EffectsClip.ABERRATION_BALANCE, 0D).floatValue());
        GL20.glUniform2f(this.uAberrationCenter, 0.5F, 0.5F);
        GL20.glUniform1f(this.uAberrationGreen, values.getOrDefault(EffectsClip.ABERRATION_GREEN, 0D).floatValue());
        GL20.glUniform1f(this.uAberrationSpectrum, values.getOrDefault(EffectsClip.ABERRATION_SPECTRUM, 0D).floatValue());

        GL20.glUniform1f(this.uVhs, values.getOrDefault(EffectsClip.VHS_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uRadialBlur, values.getOrDefault(EffectsClip.BLUR_RADIAL, 0D).floatValue());
        GL20.glUniform1f(this.uRain, values.getOrDefault(EffectsClip.RAIN_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uHeatStrength, values.getOrDefault(EffectsClip.HEAT_STRENGTH, 0D).floatValue());
        GL20.glUniform1f(this.uHeatSpeed, values.getOrDefault(EffectsClip.HEAT_SPEED, 1D).floatValue());
        GL20.glUniform1f(this.uHeatScale, values.getOrDefault(EffectsClip.HEAT_SCALE, 10D).floatValue());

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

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
 * Dedicated post-processing shader pass for anime/manga impact frames.
 */
public class ImpactFrameShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;
    private Texture tempTex;

    private int uSampler;
    private int uTexelSize;
    private int uAspect;
    private int uSeed;
    private int uStrength;
    private int uThreshold;
    private int uContrast;
    private int uEdgeStrength;
    private int uEdgeThickness;
    private int uCenter;
    private int uBlastRadius;
    private int uRaysStrength;
    private int uRaysDensity;
    private int uInvert;
    private int uDarkColor;
    private int uLightColor;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "impact_frame.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uTexelSize = GL20.glGetUniformLocation(this.program, "u_texelSize");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uSeed = GL20.glGetUniformLocation(this.program, "u_seed");
        this.uStrength = GL20.glGetUniformLocation(this.program, "u_strength");
        this.uThreshold = GL20.glGetUniformLocation(this.program, "u_threshold");
        this.uContrast = GL20.glGetUniformLocation(this.program, "u_contrast");
        this.uEdgeStrength = GL20.glGetUniformLocation(this.program, "u_edgeStrength");
        this.uEdgeThickness = GL20.glGetUniformLocation(this.program, "u_edgeThickness");
        this.uCenter = GL20.glGetUniformLocation(this.program, "u_center");
        this.uBlastRadius = GL20.glGetUniformLocation(this.program, "u_blastRadius");
        this.uRaysStrength = GL20.glGetUniformLocation(this.program, "u_raysStrength");
        this.uRaysDensity = GL20.glGetUniformLocation(this.program, "u_raysDensity");
        this.uInvert = GL20.glGetUniformLocation(this.program, "u_invert");
        this.uDarkColor = GL20.glGetUniformLocation(this.program, "u_darkColor");
        this.uLightColor = GL20.glGetUniformLocation(this.program, "u_lightColor");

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

        float strength = values.getOrDefault(EffectsClip.IMPACT_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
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

        GL20.glUniform2f(this.uTexelSize, 1F / fbW, 1F / fbH);
        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);

        float time = values.getOrDefault("effects.time", 0D).floatValue();
        float seedVal = values.getOrDefault("effects.seed", 0D).floatValue();
        GL20.glUniform1f(this.uSeed, seedVal + (float) Math.floor(time * 20F) * 0.173F);

        GL20.glUniform1f(this.uStrength, strength);
        GL20.glUniform1f(this.uThreshold, values.getOrDefault(EffectsClip.IMPACT_THRESHOLD, 0.5D).floatValue());
        GL20.glUniform1f(this.uContrast, values.getOrDefault(EffectsClip.IMPACT_CONTRAST, 0.95D).floatValue());
        GL20.glUniform1f(this.uEdgeStrength, values.getOrDefault(EffectsClip.IMPACT_EDGE_STRENGTH, 0.8D).floatValue());
        GL20.glUniform1f(this.uEdgeThickness, values.getOrDefault(EffectsClip.IMPACT_EDGE_THICKNESS, 1.5D).floatValue());

        float centerX = values.getOrDefault(EffectsClip.IMPACT_CENTER_X, 0.5D).floatValue();
        float centerY = values.getOrDefault(EffectsClip.IMPACT_CENTER_Y, 0.5D).floatValue();
        GL20.glUniform2f(this.uCenter, centerX, centerY);

        GL20.glUniform1f(this.uBlastRadius, values.getOrDefault(EffectsClip.IMPACT_BLAST_RADIUS, 0.35D).floatValue());
        GL20.glUniform1f(this.uRaysStrength, values.getOrDefault(EffectsClip.IMPACT_RAYS_STRENGTH, 0.8D).floatValue());
        GL20.glUniform1f(this.uRaysDensity, values.getOrDefault(EffectsClip.IMPACT_RAYS_DENSITY, 45D).floatValue());
        GL20.glUniform1f(this.uInvert, values.getOrDefault(EffectsClip.IMPACT_INVERT, 0D).floatValue());

        PostProcessShaderHelper.uploadColorUniform(this.uDarkColor, colorValues, EffectsClip.IMPACT_DARK_COLOR, 0xFF000000);
        PostProcessShaderHelper.uploadColorUniform(this.uLightColor, colorValues, EffectsClip.IMPACT_LIGHT_COLOR, 0xFFFFFFFF);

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

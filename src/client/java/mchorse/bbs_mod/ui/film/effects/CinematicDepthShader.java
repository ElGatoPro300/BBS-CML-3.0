package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Dedicated post-processing pass for depth-aware cinematic optical effects:
 * Underwater refraction/caustics/fog.
 */
final class CinematicDepthShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private int uSampler;
    private int uDepthSampler;
    private int uTexelSize;
    private int uAspect;
    private int uTime;
    private int uHasDepth;
    private int uUnderwaterStrength;
    private int uUnderwaterDistortion;
    private int uUnderwaterCaustics;
    private int uUnderwaterFog;
    private int uUnderwaterColor;
    private int uProjection;
    private final SceneProjection scene;

    CinematicDepthShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "cinematic_depth.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uDepthSampler = GL20.glGetUniformLocation(this.program, "u_depthSampler");
        this.uTexelSize = GL20.glGetUniformLocation(this.program, "u_texelSize");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uTime = GL20.glGetUniformLocation(this.program, "u_time");
        this.uHasDepth = GL20.glGetUniformLocation(this.program, "u_hasDepth");
        this.uProjection = GL20.glGetUniformLocation(this.program, "u_projection");
        this.uUnderwaterStrength = GL20.glGetUniformLocation(this.program, "u_underwaterStrength");
        this.uUnderwaterDistortion = GL20.glGetUniformLocation(this.program, "u_underwaterDistortion");
        this.uUnderwaterCaustics = GL20.glGetUniformLocation(this.program, "u_underwaterCaustics");
        this.uUnderwaterFog = GL20.glGetUniformLocation(this.program, "u_underwaterFog");
        this.uUnderwaterColor = GL20.glGetUniformLocation(this.program, "u_underwaterColor");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colorValues, int sceneDepthTexId, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty())
        {
            return false;
        }

        float underwaterStrength = values.getOrDefault(EffectsClip.UNDERWATER_STRENGTH, 0D).floatValue();

        if (underwaterStrength <= 0.0001F)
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

        Texture screenTex = screenCapture.get();

        GlStateManager._glUseProgram(this.program);

        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        screenTex.bind();
        GL20.glUniform1i(this.uSampler, 0);

        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sceneDepthTexId > 0 ? sceneDepthTexId : screenTex.id);
        GL20.glUniform1i(this.uDepthSampler, 1);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);

        float scale = PictureScale.get(values, "underwater", fbH);

        GL20.glUniform2f(this.uTexelSize, scale / fbW, scale / fbH);
        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);
        GL20.glUniform1f(this.uTime, values.getOrDefault("effects.time", 0D).floatValue());
        GL20.glUniform1f(this.uHasDepth, sceneDepthTexId > 0 ? 1F : 0F);
        this.scene.uploadDepth(this.uProjection);


        GL20.glUniform1f(this.uUnderwaterStrength, underwaterStrength);
        GL20.glUniform1f(this.uUnderwaterDistortion, values.getOrDefault(EffectsClip.UNDERWATER_DISTORTION, 0.5D).floatValue());
        GL20.glUniform1f(this.uUnderwaterCaustics, values.getOrDefault(EffectsClip.UNDERWATER_CAUSTICS, 0.6D).floatValue());
        GL20.glUniform1f(this.uUnderwaterFog, values.getOrDefault(EffectsClip.UNDERWATER_FOG, 0.5D).floatValue());
        PostProcessShaderHelper.uploadColorUniform(this.uUnderwaterColor, colorValues, EffectsClip.UNDERWATER_COLOR, 0xFF0A4D68);

        PostProcessShaderHelper.drawFullscreenQuad(this.vao, screenTex);

        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);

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

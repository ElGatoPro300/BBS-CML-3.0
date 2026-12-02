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
 * Multi-mip linear-space Gaussian/Dual-Kawase Screen Blur pass
 * (13-tap downsample + 9-tap progressive tent upsample with continuous mip blending).
 */
public class ScreenBlurShader
{
    private static final int MIP_COUNT = 5;

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private final PostProcessMipPyramid pyramid = new PostProcessMipPyramid(MIP_COUNT);

    private int uSampler0;
    private int uSampler1;
    private int uMode;
    private int uBlend;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "screen_blur.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler0 = GL20.glGetUniformLocation(this.program, "u_sampler0");
        this.uSampler1 = GL20.glGetUniformLocation(this.program, "u_sampler1");
        this.uMode = GL20.glGetUniformLocation(this.program, "u_mode");
        this.uBlend = GL20.glGetUniformLocation(this.program, "u_blend");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    private void drawQuad(int tex0, int tex1, int mode, float blend)
    {
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex0);
        GL20.glUniform1i(this.uSampler0, 0);

        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1 > 0 ? tex1 : tex0);
        GL20.glUniform1i(this.uSampler1, 1);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform1i(this.uMode, mode);
        GL20.glUniform1f(this.uBlend, blend);

        GL30.glBindVertexArray(this.vao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
    }

    public boolean apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty())
        {
            return false;
        }

        float strength = values.getOrDefault(EffectsClip.BLUR_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        float clampedStrength = Math.max(0F, Math.min(1F, strength));
        float level = clampedStrength * MIP_COUNT;
        int topLevel = Math.max(1, Math.min(MIP_COUNT, (int) Math.ceil(level)));
        float frac = Math.max(0F, Math.min(1F, level - (topLevel - 1)));

        MinecraftClient mc = MinecraftClient.getInstance();
        Framebuffer fb = mc.getFramebuffer();
        int fbW = Math.max(1, fb.textureWidth);
        int fbH = Math.max(1, fb.textureHeight);

        this.pyramid.ensure(fbW, fbH);
        Texture screenTex = screenCapture.get();

        RenderSystem.disableScissor();
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        GlStateManager._glUseProgram(this.program);

        /* 1. Downsample chain up to active topLevel */
        int sourceTex = screenTex.id;

        for (int i = 0; i < topLevel; i++)
        {
            this.pyramid.getDown(i).apply();
            this.drawQuad(sourceTex, 0, i == 0 ? 0 : 1, 1F);
            sourceTex = this.pyramid.getDown(i).getMainTexture().id;
        }

        /* 2. Progressive tent upsample chain back to mip 0 */
        int currentUp = this.pyramid.getDown(topLevel - 1).getMainTexture().id;

        for (int i = topLevel - 2; i >= 0; i--)
        {
            boolean isTopStep = (i == topLevel - 2);
            int baseTex = isTopStep ? this.pyramid.getDown(i).getMainTexture().id : 0;
            float blend = isTopStep ? frac : 1F;

            this.pyramid.getUp(i).apply();
            this.drawQuad(currentUp, baseTex, 2, blend);
            currentUp = this.pyramid.getUp(i).getMainTexture().id;
        }

        /* 3. Final composite onto main framebuffer */
        fb.beginWrite(true);
        this.drawQuad(screenTex.id, currentUp, 3, topLevel == 1 ? frac : 1F);

        GlStateManager._glUseProgram(0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        screenTex.unbind();
        RenderSystem.enableBlend();

        return true;
    }

    public void delete()
    {
        this.pyramid.delete();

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

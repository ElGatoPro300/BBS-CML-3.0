package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.Minecraft;

import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Multi-mip HDR linear Bloom pass (13-tap Karis downsample + progressive tent upsample).
 */
public class BloomShader
{
    private static final int MIP_COUNT = 5;

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private final Framebuffer[] mips = new Framebuffer[MIP_COUNT];
    private final Framebuffer[] upMips = new Framebuffer[MIP_COUNT - 1];
    private int cachedW;
    private int cachedH;

    private int uSampler0;
    private int uSampler1;
    private int uMode;
    private int uParams;
    private int uStrength;

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "bloom.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler0 = GL20.glGetUniformLocation(this.program, "u_sampler0");
        this.uSampler1 = GL20.glGetUniformLocation(this.program, "u_sampler1");
        this.uMode = GL20.glGetUniformLocation(this.program, "u_mode");
        this.uParams = GL20.glGetUniformLocation(this.program, "u_params");
        this.uStrength = GL20.glGetUniformLocation(this.program, "u_strength");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    private void ensureMips(int width, int height)
    {
        if (this.mips[0] != null && this.cachedW == width && this.cachedH == height)
        {
            return;
        }

        this.deleteMips();
        this.cachedW = width;
        this.cachedH = height;

        int w = Math.max(1, width / 2);
        int h = Math.max(1, height / 2);

        for (int i = 0; i < MIP_COUNT; i++)
        {
            this.mips[i] = this.createMipFbo(w, h);

            if (i < MIP_COUNT - 1)
            {
                this.upMips[i] = this.createMipFbo(w, h);
            }

            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
    }

    private Framebuffer createMipFbo(int width, int height)
    {
        Framebuffer fbo = new Framebuffer().deleteTextures();
        Texture tex = OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, GL11.GL_LINEAR);

        fbo.attach(tex, GL30.GL_COLOR_ATTACHMENT0);
        fbo.unbind();

        return fbo;
    }

    private void drawQuad(int tex0, int tex1, int mode, float strength, float threshold, float radius)
    {
        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex0);
        GL20.glUniform1i(this.uSampler0, 0);

        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1 > 0 ? tex1 : tex0);
        GL20.glUniform1i(this.uSampler1, 1);
        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform1i(this.uMode, mode);
        GL20.glUniform3f(this.uParams, strength, threshold, radius);
        GL20.glUniform1f(this.uStrength, 1F);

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

        float strength = values.getOrDefault(EffectsClip.BLOOM_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        com.mojang.blaze3d.pipeline.RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        float threshold = values.getOrDefault(EffectsClip.BLOOM_THRESHOLD, 0.8D).floatValue();
        float radius = values.getOrDefault(EffectsClip.BLOOM_RADIUS, 0.65D).floatValue();

        this.ensureMips(fbW, fbH);
        Texture screenTex = screenCapture.get();

        com.mojang.renderpearl.backend.opengl.GlStateManager._disableScissorTest();
        com.mojang.renderpearl.backend.opengl.GlStateManager._depthMask(false);
        com.mojang.renderpearl.backend.opengl.GlStateManager._disableDepthTest();
        com.mojang.renderpearl.backend.opengl.GlStateManager._disableCull();
        com.mojang.renderpearl.backend.opengl.GlStateManager._disableBlend(0);
        GlStateManager._glUseProgram(this.program);

        /* 1. Downsample chain (mip 0 uses Karis prefilter, mips 1..4 use 13-tap downsample) */
        int sourceTex = screenTex.id;

        for (int i = 0; i < MIP_COUNT; i++)
        {
            this.mips[i].apply();
            this.drawQuad(sourceTex, 0, i == 0 ? 0 : 1, strength, threshold, radius);
            sourceTex = this.mips[i].getMainTexture().id;
        }

        /* 2. Progressive tent upsample chain */
        int currentUp = this.mips[MIP_COUNT - 1].getMainTexture().id;

        for (int i = MIP_COUNT - 2; i >= 0; i--)
        {
            this.upMips[i].apply();
            this.drawQuad(currentUp, this.mips[i].getMainTexture().id, 2, strength, threshold, radius);
            currentUp = this.upMips[i].getMainTexture().id;
        }

        /* 3. Final composite onto main framebuffer */
        mchorse.bbs_mod.graphics.Framebuffer.bindMinecraft(fb);
        this.drawQuad(screenTex.id, currentUp, 3, strength, threshold, radius);

        GlStateManager._glUseProgram(0);
        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        com.mojang.renderpearl.backend.opengl.GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        screenTex.unbind();
        com.mojang.renderpearl.backend.opengl.GlStateManager._enableBlend(0);

        return true;
    }

    private void deleteMips()
    {
        for (int i = 0; i < MIP_COUNT; i++)
        {
            if (this.mips[i] != null)
            {
                this.mips[i].delete();
                this.mips[i] = null;
            }
            if (i < MIP_COUNT - 1 && this.upMips[i] != null)
            {
                this.upMips[i].delete();
                this.upMips[i] = null;
            }
        }
    }

    public void delete()
    {
        this.deleteMips();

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
        this.cachedW = this.cachedH = 0;
        this.initialized = this.failed = false;
    }
}

package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.resources.Link;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Multi-mip HDR linear Bloom pass (13-tap Karis downsample + progressive tent upsample).
 */
public class BloomShader
{
    private static final int MIP_COUNT = 5;
    /** The quad is drawn without the samplers of the units before it. */
    private static final int DIRT_UNIT = 3;

    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private final PostProcessMipPyramid pyramid = new PostProcessMipPyramid(MIP_COUNT);

    private int uSampler0;
    private int uSampler1;
    private int uMode;
    private int uParams;
    private int uStrength;
    /** Draws the dirt smooth without changing its texture, which something else may use. */
    private int sampler;
    private int uDirt;
    private int uDirtSize;
    private int uDirtStrength;
    private int uDirtColor;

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
        this.uDirt = GL20.glGetUniformLocation(this.program, "u_dirt");
        this.uDirtSize = GL20.glGetUniformLocation(this.program, "u_dirtSize");
        this.uDirtStrength = GL20.glGetUniformLocation(this.program, "u_dirtStrength");
        this.uDirtColor = GL20.glGetUniformLocation(this.program, "u_dirtColor");
        this.uStrength = GL20.glGetUniformLocation(this.program, "u_strength");

        int[] quadHandles = PostProcessShaderHelper.createFullscreenQuad();

        this.sampler = GL33.glGenSamplers();
        GL33.glSamplerParameteri(this.sampler, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL33.glSamplerParameteri(this.sampler, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL33.glSamplerParameteri(this.sampler, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL33.glSamplerParameteri(this.sampler, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        this.vao = quadHandles[0];
        this.vbo = quadHandles[1];
        this.initialized = true;
    }

    private void drawQuad(int tex0, int tex1, int mode, float strength, float threshold, float radius)
    {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex0);
        GL20.glUniform1i(this.uSampler0, 0);

        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1 > 0 ? tex1 : tex0);
        GL20.glUniform1i(this.uSampler1, 1);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);

        GL20.glUniform1i(this.uMode, mode);
        GL20.glUniform3f(this.uParams, strength, threshold, radius);
        GL20.glUniform1f(this.uStrength, 1F);

        PostProcessShaderHelper.drawQuad(this.vao);
    }

    public boolean apply(Map<String, Double> values, Map<String, Integer> colors, Map<String, Link> textures, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty())
        {
            return false;
        }

        float strength = values.getOrDefault(EffectsClip.BLOOM_STRENGTH, 0D).floatValue();

        float dirt = values.getOrDefault(EffectsClip.BLOOM_DIRT, 0D).floatValue();
        Link dirtLink = textures == null || dirt <= 0.0001F ? null : textures.get(EffectsClip.BLOOM_DIRT);
        Texture dirtTex = dirtLink == null ? null : BBSModClient.getTextures().getTexture(dirtLink);

        if (strength <= 0.0001F && dirtTex == null)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);
        float threshold = values.getOrDefault(EffectsClip.BLOOM_THRESHOLD, 0.8D).floatValue();
        float radius = values.getOrDefault(EffectsClip.BLOOM_RADIUS, 0.65D).floatValue();

        this.pyramid.ensure(fbW, fbH);
        Texture screenTex = screenCapture.get();

        GlStateManager._disableScissorTest();
        GlStateManager._depthMask(false);
        GlStateManager._disableDepthTest();
        GlStateManager._disableCull();
        GlStateManager._disableBlend(0);
        GlStateManager._glUseProgram(this.program);

        /* 1. Downsample chain (mip 0 uses Karis prefilter, mips 1..4 use 13-tap downsample) */
        int sourceTex = screenTex.id;

        for (int i = 0; i < MIP_COUNT; i++)
        {
            this.pyramid.getDown(i).apply();
            this.drawQuad(sourceTex, 0, i == 0 ? 0 : 1, strength, threshold, radius);
            sourceTex = this.pyramid.getDown(i).getMainTexture().id;
        }

        /* 2. Progressive tent upsample chain */
        int currentUp = this.pyramid.getDown(MIP_COUNT - 1).getMainTexture().id;

        for (int i = MIP_COUNT - 2; i >= 0; i--)
        {
            this.pyramid.getUp(i).apply();
            this.drawQuad(currentUp, this.pyramid.getDown(i).getMainTexture().id, 2, strength, threshold, radius);
            currentUp = this.pyramid.getUp(i).getMainTexture().id;
        }

        /* 3. Final composite onto main framebuffer */
        RenderBackend.bindFramebuffer(fb);
        this.uploadDirt(values, colors, dirtTex, dirt, (float) fbW / fbH);
        this.drawQuad(screenTex.id, currentUp, 3, strength, threshold, radius);

        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + DIRT_UNIT);
        GL33.glBindSampler(DIRT_UNIT, 0);
        GlStateManager._bindTexture(0);
        GlStateManager._glUseProgram(0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        screenTex.unbind();
        GlStateManager._enableBlend(0);

        return true;
    }

    /** The picture keeps its shape and covers the whole one, however wide this is. */
    private void uploadDirt(Map<String, Double> values, Map<String, Integer> colors, Texture texture, float strength, float aspect)
    {
        GL20.glUniform1i(this.uDirt, DIRT_UNIT);
        GL20.glUniform1f(this.uDirtStrength, texture == null ? 0F : strength);

        if (texture == null)
        {
            return;
        }

        float shape = aspect * Math.max(1, texture.height) / Math.max(1, texture.width);
        float size = Math.max(0.1F, values.getOrDefault(EffectsClip.BLOOM_DIRT_SIZE, 1D).floatValue());

        texture.bind(DIRT_UNIT);
        GL33.glBindSampler(DIRT_UNIT, this.sampler);
        GL20.glUniform2f(this.uDirtSize, Math.min(1F, shape) / size, Math.min(1F, 1F / shape) / size);
        PostProcessShaderHelper.uploadColorUniform(this.uDirtColor, colors, EffectsClip.BLOOM_DIRT_COLOR, 0xFFFFFFFF);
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

        if (this.sampler != 0)
        {
            GL33.glDeleteSamplers(this.sampler);
        }

        this.program = this.vao = this.vbo = this.sampler = 0;
        this.initialized = this.failed = false;
    }
}

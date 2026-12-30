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
 * Dedicated post-processing pass for stylized effects:
 * Pixelate/Retro (with Bayer dither & quantization), Digital Glitch,
 * Anime Speedlines, CRT Monitor, and Comic Halftone.
 */
final class StylizedShader
{
    private boolean initialized;
    private boolean failed;
    private int program;
    private int vao;
    private int vbo;

    private int uSampler;
    private int uDepthSampler;
    private int uHasDepth;
    private int uTexelSize;
    private int uAspect;
    private int uTime;
    private int uSeed;
    private int uPixelate;
    private int uGlitch;
    private int uSpeedlines;
    private int uSpeedlinesColor;
    private int uCrt;
    private int uHalftone;
    private int uHalftoneDepth;
    private int uHalftoneComic;
    private int uProjection;
    private final SceneProjection scene;

    StylizedShader(SceneProjection scene)
    {
        this.scene = scene;
    }

    private void init()
    {
        if (this.initialized || this.failed)
        {
            return;
        }

        this.program = PostProcessShaderHelper.compileProgram("scene_effects.vsh", "stylized.fsh");

        if (this.program == 0)
        {
            this.delete();
            this.failed = true;

            return;
        }

        this.uSampler = GL20.glGetUniformLocation(this.program, "u_sampler");
        this.uDepthSampler = GL20.glGetUniformLocation(this.program, "u_depthSampler");
        this.uHasDepth = GL20.glGetUniformLocation(this.program, "u_hasDepth");
        this.uProjection = GL20.glGetUniformLocation(this.program, "u_projection");
        this.uTexelSize = GL20.glGetUniformLocation(this.program, "u_texelSize");
        this.uAspect = GL20.glGetUniformLocation(this.program, "u_aspect");
        this.uTime = GL20.glGetUniformLocation(this.program, "u_time");
        this.uSeed = GL20.glGetUniformLocation(this.program, "u_seed");
        this.uPixelate = GL20.glGetUniformLocation(this.program, "u_pixelate");
        this.uGlitch = GL20.glGetUniformLocation(this.program, "u_glitch");
        this.uSpeedlines = GL20.glGetUniformLocation(this.program, "u_speedlines");
        this.uSpeedlinesColor = GL20.glGetUniformLocation(this.program, "u_speedlinesColor");
        this.uCrt = GL20.glGetUniformLocation(this.program, "u_crt");
        this.uHalftone = GL20.glGetUniformLocation(this.program, "u_halftone");
        this.uHalftoneDepth = GL20.glGetUniformLocation(this.program, "u_halftoneDepth");
        this.uHalftoneComic = GL20.glGetUniformLocation(this.program, "u_halftoneComic");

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

        float pixelateStr = values.getOrDefault(EffectsClip.PIXELATE_STRENGTH, 0D).floatValue();
        float glitchStr = values.getOrDefault(EffectsClip.GLITCH_STRENGTH, 0D).floatValue();
        float speedlinesStr = values.getOrDefault(EffectsClip.SPEEDLINES_STRENGTH, 0D).floatValue();
        float crtStr = values.getOrDefault(EffectsClip.CRT_STRENGTH, 0D).floatValue();
        float halftoneStr = values.getOrDefault(EffectsClip.HALFTONE_STRENGTH, 0D).floatValue();

        if (pixelateStr <= 0.0001F && glitchStr <= 0.0001F && speedlinesStr <= 0.0001F
            && crtStr <= 0.0001F && halftoneStr <= 0.0001F)
        {
            return false;
        }

        this.init();

        if (this.failed || this.program == 0)
        {
            return false;
        }

        Framebuffer fb = MinecraftClient.getInstance().getFramebuffer();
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

        GL20.glUniform1f(this.uHasDepth, sceneDepthTexId > 0 ? 1F : 0F);
        this.scene.uploadDepth(this.uProjection);
        GL20.glUniform2f(this.uTexelSize, 1F / fbW, 1F / fbH);
        GL20.glUniform1f(this.uAspect, (float) fbW / (float) fbH);
        GL20.glUniform1f(this.uTime, values.getOrDefault("effects.time", 0D).floatValue());
        GL20.glUniform1f(this.uSeed, values.getOrDefault("effects.seed", 0D).floatValue());

        GL20.glUniform4f(this.uPixelate,
            pixelateStr,
            values.getOrDefault(EffectsClip.PIXELATE_SIZE, 6D).floatValue() * PictureScale.get(values, "pixelate", fbH),
            values.getOrDefault(EffectsClip.PIXELATE_COLORS, 0D).floatValue(),
            values.getOrDefault(EffectsClip.PIXELATE_DITHER, 0D).floatValue());

        GL20.glUniform3f(this.uGlitch,
            glitchStr,
            values.getOrDefault(EffectsClip.GLITCH_BLOCKS, 16D).floatValue(),
            values.getOrDefault(EffectsClip.GLITCH_SPEED, 8D).floatValue());

        GL20.glUniform4f(this.uSpeedlines,
            speedlinesStr,
            values.getOrDefault(EffectsClip.SPEEDLINES_DENSITY, 48D).floatValue(),
            values.getOrDefault(EffectsClip.SPEEDLINES_RADIUS, 0.45D).floatValue(),
            values.getOrDefault(EffectsClip.SPEEDLINES_SPEED, 10D).floatValue());
        PostProcessShaderHelper.uploadColorUniform(this.uSpeedlinesColor, colorValues, EffectsClip.SPEEDLINES_COLOR, 0xFFFFFFFF);

        GL20.glUniform4f(this.uCrt,
            crtStr,
            values.getOrDefault(EffectsClip.CRT_CURVATURE, 0.35D).floatValue(),
            values.getOrDefault(EffectsClip.CRT_SCANLINES, 0.5D).floatValue(),
            Math.max(1, Math.round(PictureScale.get(values, "crt", fbH))));

        GL20.glUniform3f(this.uHalftone,
            halftoneStr,
            values.getOrDefault(EffectsClip.HALFTONE_SCALE, 90D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_ANGLE, 45D).floatValue());

        GL20.glUniform4f(this.uHalftoneDepth,
            values.getOrDefault(EffectsClip.HALFTONE_DEPTH, 0D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_FOCUS_DISTANCE, 0.15D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_FOCUS_RANGE, 0.08D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_AUTOFOCUS, 0D).floatValue());

        GL20.glUniform3f(this.uHalftoneComic,
            values.getOrDefault(EffectsClip.HALFTONE_CMYK_SHIFT, 0.4D).floatValue(),
            values.getOrDefault(EffectsClip.HALFTONE_HATCHING, 0.35D).floatValue(),
            PictureScale.get(values, "halftone", fbH));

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

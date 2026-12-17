package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Multi-mip HDR linear Bloom pass (13-tap Karis downsample + progressive tent upsample).
 */
public class BloomShader
{
    private static final int MIP_COUNT = 5;

    private final PostProcessMipPyramid pyramid = new PostProcessMipPyramid(MIP_COUNT);

    private void drawQuad(int tex0, int tex1, int mode, float strength, float threshold, float radius)
    {
        PostProcessPipelines.BLOOM.set("u_mode", mode);
        PostProcessPipelines.BLOOM.set("u_params", strength, threshold, radius);
        PostProcessPipelines.BLOOM.set("u_strength", 1F);
        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.bloomPipeline, tex0, tex1 > 0 ? tex1 : tex0, 0);
    }

    public boolean apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.bloomPipeline == null)
        {
            return false;
        }

        float strength = values.getOrDefault(EffectsClip.BLOOM_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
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
        this.drawQuad(screenTex.id, currentUp, 3, strength, threshold, radius);

        return true;
    }

    public void delete()
    {
        this.pyramid.delete();
    }
}

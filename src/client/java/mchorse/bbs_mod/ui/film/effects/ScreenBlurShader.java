package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.camera.clips.effects.EffectsClip;
import mchorse.bbs_mod.graphics.RenderBackend;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.Map;
import java.util.function.Supplier;

/**
 * Multi-mip linear-space Gaussian/Dual-Kawase Screen Blur pass
 * (13-tap downsample + 9-tap progressive tent upsample with continuous mip blending).
 */
public class ScreenBlurShader
{
    private static final int MIP_COUNT = 5;

    private final PostProcessMipPyramid pyramid = new PostProcessMipPyramid(MIP_COUNT);

    private void drawQuad(int tex0, int tex1, int mode, float blend)
    {
        PostProcessPipelines.SCREEN_BLUR.set("u_mode", mode);
        PostProcessPipelines.SCREEN_BLUR.set("u_blend", blend);
        PostProcessShaderHelper.drawFullscreenPass(PostProcessPipelines.screenBlurPipeline, tex0, tex1 > 0 ? tex1 : tex0, 0);
    }

    public boolean apply(Map<String, Double> values, Supplier<Texture> screenCapture)
    {
        if (values == null || values.isEmpty() || PostProcessPipelines.screenBlurPipeline == null)
        {
            return false;
        }

        float strength = values.getOrDefault(EffectsClip.BLUR_STRENGTH, 0D).floatValue();

        if (strength <= 0.0001F)
        {
            return false;
        }

        float clampedStrength = Math.max(0F, Math.min(1F, strength));
        float level = clampedStrength * MIP_COUNT;
        int topLevel = Math.max(1, Math.min(MIP_COUNT, (int) Math.ceil(level)));
        float frac = Math.max(0F, Math.min(1F, level - (topLevel - 1)));

        Minecraft mc = Minecraft.getInstance();
        RenderTarget fb = mc.gameRenderer.mainRenderTarget();
        int fbW = Math.max(1, fb.width);
        int fbH = Math.max(1, fb.height);

        this.pyramid.ensure(fbW, fbH);
        Texture screenTex = screenCapture.get();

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
        RenderBackend.bindFramebuffer(fb);
        this.drawQuad(screenTex.id, currentUp, 3, topLevel == 1 ? frac : 1F);

        return true;
    }

    public void delete()
    {
        this.pyramid.delete();
    }
}

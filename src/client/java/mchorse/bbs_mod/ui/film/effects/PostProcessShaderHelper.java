package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.FullscreenPass;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.graphics.uniform.UniformBlock;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

import java.util.Map;

/**
 * Shared RenderPearl helper for fullscreen post-processing shader passes.
 */
public final class PostProcessShaderHelper
{
    public static Texture captureFramebuffer(RenderTarget fb, Texture tempTex)
    {
        int fbW = fb.width;
        int fbH = fb.height;

        if (tempTex == null)
        {
            tempTex = new Texture();
            tempTex.setFormat(TextureFormat.RGBA_U8);
            tempTex.setFilter(FilterMode.LINEAR);
            tempTex.setWrap(AddressMode.CLAMP_TO_EDGE);
        }

        if (tempTex.width != fbW || tempTex.height != fbH)
        {
            tempTex.setSize(fbW, fbH);
        }

        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture src = fb.getColorTexture();
        GpuTexture dst = tempTex.getGpuTexture();

        if (device != null && src != null && !src.isClosed() && dst != null && !dst.isClosed())
        {
            device.createCommandEncoder().copyTextureToTexture(src, dst, 0, 0, 0, 0, 0, fbW, fbH);
        }

        return tempTex;
    }

    /** @param textures the one of each sampler, in order; 0 for none, but for the first one */
    public static void drawFullscreenPass(RenderPipeline pipeline, int... textures)
    {
        if (pipeline == null)
        {
            return;
        }

        GlState._disableScissorTest();
        GlState._disableDepthTest();
        GlState._disableCull();
        GlState._disableBlend();

        for (int unit = 0; unit < textures.length; unit++)
        {
            if (unit == 0 || textures[unit] > 0)
            {
                ShaderDrawScope.setShaderTexture(unit, textures[unit]);
            }
        }

        FullscreenPass.draw(pipeline);

        for (int unit = textures.length - 1; unit >= 0; unit--)
        {
            if (unit == 0 || textures[unit] > 0)
            {
                ShaderDrawScope.setShaderTexture(unit, 0);
            }
        }

        GlState._enableBlend();
    }

    public static void setColorUniform(UniformBlock block, String field, Map<String, Integer> colorValues, String key, int defaultColor)
    {
        int c = colorValues != null && colorValues.containsKey(key) ? colorValues.get(key) : defaultColor;
        float r = ((c >> 16) & 0xFF) / 255F;
        float g = ((c >> 8) & 0xFF) / 255F;
        float b = (c & 0xFF) / 255F;

        block.set(field, r, g, b);
    }

    private PostProcessShaderHelper()
    {}
}

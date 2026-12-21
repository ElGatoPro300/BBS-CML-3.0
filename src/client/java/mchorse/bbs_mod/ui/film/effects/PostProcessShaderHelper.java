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

    public static void drawFullscreenPass(RenderPipeline pipeline, int tex0, int tex1, int tex2)
    {
        if (pipeline == null)
        {
            return;
        }

        GlState._disableScissorTest();
        GlState._disableDepthTest();
        GlState._disableCull();
        GlState._disableBlend();

        ShaderDrawScope.setShaderTexture(0, tex0);

        if (tex1 > 0)
        {
            ShaderDrawScope.setShaderTexture(1, tex1);
        }

        if (tex2 > 0)
        {
            ShaderDrawScope.setShaderTexture(2, tex2);
        }

        FullscreenPass.draw(pipeline);

        if (tex2 > 0)
        {
            ShaderDrawScope.setShaderTexture(2, 0);
        }

        if (tex1 > 0)
        {
            ShaderDrawScope.setShaderTexture(1, 0);
        }

        ShaderDrawScope.setShaderTexture(0, 0);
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

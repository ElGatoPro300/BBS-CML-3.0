package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.ShaderDrawScope;
import mchorse.bbs_mod.graphics.texture.Texture;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** Sampling belongs to the source texture; never overwrite its pixels or parameters. */
final class ColorTextureSampling
{
    final int width;
    final int height;

    ColorTextureSampling()
    {
        TextureHandle bound = ShaderDrawScope.getBoundTexture(0);
        int w = 0;
        int h = 0;

        if (bound instanceof Texture texture)
        {
            w = texture.width;
            h = texture.height;
        }
        else if (bound != null && bound.textureView() != null)
        {
            GpuTextureView view = bound.textureView();

            if (!view.isClosed())
            {
                w = view.getWidth(0);
                h = view.getHeight(0);
            }
        }

        this.width = w;
        this.height = h;
    }

    void apply(Texture target)
    {
        target.setFilter(FilterMode.NEAREST);
        target.setWrap(AddressMode.REPEAT);
    }
}

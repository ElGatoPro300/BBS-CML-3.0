package mchorse.bbs_mod.graphics.texture;

import net.minecraft.client.renderer.texture.TextureHandle;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;

/** Draws a texture smooth without changing it, as something else may use it. */
public record SmoothTexture(GpuTextureView textureView) implements TextureHandle
{
    @Override
    public GpuSampler sampler()
    {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }
}

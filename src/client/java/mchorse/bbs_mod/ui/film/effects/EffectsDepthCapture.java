package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.GpuTextureRegistry;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import mchorse.bbs_mod.utils.iris.IrisDepthBridge;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuTexture;

/** Owns a stable world-depth snapshot, independent of the last framebuffer a render pass left bound. */
final class EffectsDepthCapture
{
    private Texture texture;

    Texture texture()
    {
        return this.texture;
    }

    boolean capture()
    {
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        GpuTexture depthGpu = main != null ? main.getDepthTexture() : null;
        int width = main != null ? main.width : 0;
        int height = main != null ? main.height : 0;
        IrisDepthBridge.SceneDepth iris = BBSRendering.isIrisShadersEnabled() ? IrisDepthBridge.sceneDepth() : null;

        if (iris != null)
        {
            GpuTexture irisGpu = GpuTextureRegistry.resolveTexture(iris.texture());

            if (irisGpu != null && !irisGpu.isClosed())
            {
                depthGpu = irisGpu;
                width = iris.width();
                height = iris.height();
            }
        }

        if (depthGpu == null || depthGpu.isClosed() || width <= 0 || height <= 0)
        {
            return false;
        }

        if (this.texture == null || this.texture.width != width || this.texture.height != height)
        {
            if (this.texture != null)
            {
                this.texture.delete();
            }

            this.texture = OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST);
        }

        OffscreenTextures.copyDepth(this.texture, depthGpu, 0, 0);

        return true;
    }

    void delete()
    {
        if (this.texture != null)
        {
            this.texture.delete();
            this.texture = null;
        }
    }
}

package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;

/** Shared texture allocation and scene-depth copying for geometry post-processing. */
public final class OffscreenTextures
{
    public static Texture create(int width, int height, TextureFormat format, FilterMode filter)
    {
        Texture texture = new Texture();
        texture.setFormat(format);
        texture.setSize(width, height);
        texture.setFilter(filter);
        texture.setWrap(AddressMode.CLAMP_TO_EDGE);
        texture.setMaxMipLevel(0);
        return texture;
    }

    /** With the number of OpenGL that the shared code has. */
    public static Texture create(int width, int height, TextureFormat format, int filter)
    {
        return create(width, height, format, filter == 0x2600 ? FilterMode.NEAREST : FilterMode.LINEAR);
    }

    /** Nothing to check: a pass says itself what is missing. */
    public static void check()
    {}

    public static void copyDepth(Texture target, int framebuffer, int x, int y)
    {
        copyDepth(target, resolveCurrentDepth(), x, y);
    }

    public static void copyDepth(Texture target, GpuTexture sourceDepth, int x, int y)
    {
        GpuDevice device = RenderSystem.tryGetDevice();
        GpuTexture dst = target == null ? null : target.getGpuTexture();

        if (device == null || sourceDepth == null || sourceDepth.isClosed() || dst == null || dst.isClosed())
        {
            return;
        }

        if (sourceDepth.getFormat() != dst.getFormat())
        {
            return;
        }

        int srcX = Math.max(0, x);
        int srcY = Math.max(0, y);
        int width = Math.min(target.width, sourceDepth.getWidth(0) - srcX);
        int height = Math.min(target.height, sourceDepth.getHeight(0) - srcY);

        if (width > 0 && height > 0)
        {
            device.createCommandEncoder().copyTextureToTexture(sourceDepth, dst, 0, 0, 0, srcX, srcY, width, height);
        }
    }

    private static GpuTexture resolveCurrentDepth()
    {
        OffscreenTarget offscreen = OffscreenTarget.current();

        if (offscreen != null && offscreen.depthView() != null && !offscreen.depthView().isClosed())
        {
            return offscreen.depthView().texture();
        }

        Framebuffer fb = Framebuffer.current();

        if (fb != null)
        {
            GpuTextureView depth = fb.getDepthTextureView();

            if (depth != null && !depth.isClosed())
            {
                return depth.texture();
            }
        }

        RenderTarget mcBound = Framebuffer.currentMinecraft();

        if (mcBound != null && mcBound.getDepthTexture() != null && !mcBound.getDepthTexture().isClosed())
        {
            return mcBound.getDepthTexture();
        }

        Minecraft client = Minecraft.getInstance();
        RenderTarget main = client.gameRenderer != null ? client.getMainRenderTarget() : null;

        return main != null ? main.getDepthTexture() : null;
    }

    private OffscreenTextures()
    {}
}

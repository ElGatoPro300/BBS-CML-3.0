package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import net.minecraft.client.Minecraft;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.device.GpuDevice;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** Shared texture allocation and scene-depth copying for geometry post-processing. */
public final class OffscreenTextures
{
    public static Texture create(int width, int height, TextureFormat format, int filter)
    {
        Texture texture = new Texture();
        texture.setFormat(format);
        texture.setSize(width, height);
        texture.setFilter(filter);
        texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
        texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);
        return texture;
    }

    public static void check()
    {
        if (!GlState.isOpenGl())
        {
            return;
        }

        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            throw new IllegalStateException("Incomplete post-processing framebuffer: " + status);
        }
    }

    public static void copyDepth(Texture target, int framebuffer, int x, int y)
    {
        if (!GlState.isOpenGl())
        {
            copyDepth(target, resolveCurrentDepth(), x, y);

            return;
        }

        GlState._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        GlState._activeTexture(GL13.GL_TEXTURE0);
        GlState._bindTexture(target.id);
        /* Copying avoids the identical-format restriction of depth blits in Iris / UI. */
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, target.width, target.height);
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
        RenderTarget main = client.gameRenderer != null ? client.gameRenderer.mainRenderTarget() : null;

        return main != null ? main.getDepthTexture() : null;
    }

    private OffscreenTextures()
    {}
}

package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.renderpearl.backend.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Reusable HDR capture or filtering target, owned by the glow renderer. */
final class GlowTargets implements AutoCloseable
{
    Framebuffer buffer;
    int width;
    int height;
    private final boolean depth;

    GlowTargets(boolean depth)
    {
        this.depth = depth;
    }

    void ensure(int width, int height)
    {
        if (this.buffer != null && this.width == width && this.height == height)
        {
            return;
        }
        this.close();
        this.width = width;
        this.height = height;
        this.buffer = new Framebuffer().deleteTextures();
        this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, GL11.GL_LINEAR), GL30.GL_COLOR_ATTACHMENT0);
        if (this.depth)
        {
            this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST), GL30.GL_DEPTH_ATTACHMENT);
        }
        OffscreenTextures.check();
    }

    void clear()
    {
        this.buffer.bind();
        GlStateManager._disableScissorTest();
        BBSRendering.colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
        if (this.depth)
        {
            DepthConvention.clearDepthAttachment();
        }
    }

    @Override
    public void close()
    {
        if (this.buffer != null)
        {
            this.buffer.delete();
        }
        this.buffer = null;
    }
}

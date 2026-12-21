package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.DepthConvention;
import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.renderpearl.api.textures.FilterMode;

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
        this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, FilterMode.LINEAR));
        if (this.depth)
        {
            this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST));
        }
    }

    void clear()
    {
        this.buffer.bind();
        if (this.depth)
        {
            DepthConvention.clearColorAndDepth();
        }
        else
        {
            DepthConvention.clearColor();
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

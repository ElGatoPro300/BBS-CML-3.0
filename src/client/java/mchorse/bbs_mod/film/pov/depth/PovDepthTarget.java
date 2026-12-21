package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.renderpearl.api.textures.FilterMode;

/** Owned depth storage. Call allocation/copy operations inside a RenderPassState scope. */
final class PovDepthTarget implements AutoCloseable
{
    Framebuffer buffer;

    Texture texture()
    {
        return this.buffer.getMainTexture();
    }

    void ensure(int width, int height)
    {
        if (this.buffer == null)
        {
            this.buffer = new Framebuffer().deleteTextures();
            this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, FilterMode.NEAREST));
        }
        else if (this.texture().width != width || this.texture().height != height)
        {
            this.buffer.resize(width, height);
        }
    }

    void capture(int source, int x, int y, int width, int height)
    {
        this.ensure(width, height);
        OffscreenTextures.copyDepth(this.texture(), source, x, y);
    }

    @Override
    public void close()
    {
        if (this.buffer != null)
        {
            this.buffer.delete();
            this.buffer = null;
        }
    }
}

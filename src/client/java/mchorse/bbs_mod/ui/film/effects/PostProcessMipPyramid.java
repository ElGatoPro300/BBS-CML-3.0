package mchorse.bbs_mod.ui.film.effects;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * Shared HDR mip-chain framebuffer pyramid for multi-pass post-processing
 * filters such as Bloom and Screen Blur.
 */
final class PostProcessMipPyramid
{
    private final int levels;
    private final Framebuffer[] downMips;
    private final Framebuffer[] upMips;
    private int cachedW;
    private int cachedH;

    PostProcessMipPyramid(int levels)
    {
        this.levels = Math.max(1, levels);
        this.downMips = new Framebuffer[this.levels];
        this.upMips = new Framebuffer[Math.max(0, this.levels - 1)];
    }

    int getLevels()
    {
        return this.levels;
    }

    Framebuffer getDown(int index)
    {
        return this.downMips[index];
    }

    Framebuffer getUp(int index)
    {
        return this.upMips[index];
    }

    void ensure(int width, int height)
    {
        if (this.downMips[0] != null && this.cachedW == width && this.cachedH == height)
        {
            return;
        }

        this.delete();
        this.cachedW = width;
        this.cachedH = height;

        int w = Math.max(1, width / 2);
        int h = Math.max(1, height / 2);

        for (int i = 0; i < this.levels; i++)
        {
            this.downMips[i] = this.createMipFbo(w, h);

            if (i < this.upMips.length)
            {
                this.upMips[i] = this.createMipFbo(w, h);
            }

            w = Math.max(1, w / 2);
            h = Math.max(1, h / 2);
        }
    }

    private Framebuffer createMipFbo(int width, int height)
    {
        Framebuffer fbo = new Framebuffer().deleteTextures();
        Texture tex = OffscreenTextures.create(width, height, TextureFormat.RGBA_F16, GL11.GL_LINEAR);

        fbo.attach(tex, GL30.GL_COLOR_ATTACHMENT0);
        fbo.unbind();

        return fbo;
    }

    void delete()
    {
        for (int i = 0; i < this.levels; i++)
        {
            if (this.downMips[i] != null)
            {
                this.downMips[i].delete();
                this.downMips[i] = null;
            }
            if (i < this.upMips.length && this.upMips[i] != null)
            {
                this.upMips[i].delete();
                this.upMips[i] = null;
            }
        }

        this.cachedW = 0;
        this.cachedH = 0;
    }
}

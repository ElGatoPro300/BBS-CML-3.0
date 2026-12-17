package mchorse.bbs_mod.film.pov.depth;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.GlState;
import mchorse.bbs_mod.graphics.OffscreenTextures;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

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
            this.buffer.attach(OffscreenTextures.create(width, height, TextureFormat.DEPTH_F24, GL11.GL_NEAREST), GL30.GL_DEPTH_ATTACHMENT);
            if (GlState.isOpenGl())
            {
                GL11.glDrawBuffer(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
            }
            OffscreenTextures.check();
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

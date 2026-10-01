package mchorse.bbs_mod.forms.renderers.outline;

import mchorse.bbs_mod.graphics.Framebuffer;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.blaze3d.opengl.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;

/** One set per view, shared by all outlined roots and their attached geometry. */
final class OutlineTargets implements AutoCloseable
{
    Framebuffer mask;
    Framebuffer horizontal;
    Texture sceneDepth;
    int width;
    int height;

    private static Texture texture(int width, int height, TextureFormat format)
    {
        Texture texture = new Texture();
        texture.setFormat(format);
        texture.setSize(width, height);
        texture.setFilter(GL11.GL_NEAREST);
        texture.setWrap(GL13.GL_CLAMP_TO_EDGE);
        texture.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);

        return texture;
    }

    private static void check()
    {
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);

        if (status != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            throw new IllegalStateException("Incomplete outline framebuffer: " + status);
        }
    }

    void ensure(int width, int height)
    {
        if (this.mask != null && this.width == width && this.height == height)
        {
            return;
        }

        this.close();
        this.width = width;
        this.height = height;
        this.mask = new Framebuffer().deleteTextures();
        this.mask.attach(texture(width, height, TextureFormat.RGBA_U8), GL30.GL_COLOR_ATTACHMENT0);
        this.mask.attach(texture(width, height, TextureFormat.RGBA_F32), GL30.GL_COLOR_ATTACHMENT1);
        this.mask.attach(texture(width, height, TextureFormat.DEPTH_F24), GL30.GL_DEPTH_ATTACHMENT);
        this.mask.attachments(2);
        check();
        this.horizontal = new Framebuffer().deleteTextures();
        this.horizontal.attach(texture(width, height, TextureFormat.RGBA_U8), GL30.GL_COLOR_ATTACHMENT0);
        check();
        this.sceneDepth = texture(width, height, TextureFormat.DEPTH_F24);
    }

    void clear()
    {
        this.mask.bind();
        GlStateManager._disableScissorTest();
        GlStateManager._colorMask(true, true, true, true);
        GlStateManager._depthMask(true);
        GL30.glClearBufferfv(GL30.GL_COLOR, 0, new float[] {0F, 0F, 0F, 0F});
        GL30.glClearBufferfv(GL30.GL_COLOR, 1, new float[] {0F, 0F, 0F, 0F});
        GL30.glClearBufferfv(GL30.GL_DEPTH, 0, new float[] {1F});
    }

    void copySceneDepth(int framebuffer, int x, int y)
    {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        GlStateManager._bindTexture(this.sceneDepth.id);
        /* Copying depth avoids the identical-format restriction of depth blits (Iris / UI). */
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, this.width, this.height);
    }

    @Override
    public void close()
    {
        if (this.mask != null)
        {
            this.mask.delete();
        }
        if (this.horizontal != null)
        {
            this.horizontal.delete();
        }
        if (this.sceneDepth != null)
        {
            this.sceneDepth.delete();
        }
        this.mask = null;
        this.horizontal = null;
        this.sceneDepth = null;
    }
}

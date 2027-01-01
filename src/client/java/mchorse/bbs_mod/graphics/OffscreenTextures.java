package mchorse.bbs_mod.graphics;

import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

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
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE)
        {
            throw new IllegalStateException("Incomplete post-processing framebuffer: " + status);
        }
    }

    public static void copyDepth(Texture target, int framebuffer, int x, int y)
    {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.bindTexture(target.id);
        /* Copying avoids the identical-format restriction of depth blits in Iris / UI. */
        GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, x, y, target.width, target.height);
    }

    private OffscreenTextures()
    {}
}

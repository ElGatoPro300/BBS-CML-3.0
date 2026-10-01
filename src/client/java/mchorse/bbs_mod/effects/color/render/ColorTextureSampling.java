package mchorse.bbs_mod.effects.color.render;

import mchorse.bbs_mod.graphics.texture.Texture;

import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/** Sampling belongs to the source texture; never overwrite its pixels or parameters. */
final class ColorTextureSampling
{
    final int width;
    final int height;
    private final int minFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
    private final int magFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
    private final int wrapS = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S);
    private final int wrapT = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T);
    private final float minLod = GL11.glGetTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MIN_LOD);
    private final float maxLod = GL11.glGetTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD);
    private final float lodBias = GL11.glGetTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS);
    private final float[] border = new float[4];
    private final float anisotropy;
    private final int maxLevel;

    ColorTextureSampling()
    {
        int base = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL);
        int max = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL);

        this.width = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, base, GL11.GL_TEXTURE_WIDTH);
        this.height = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, base, GL11.GL_TEXTURE_HEIGHT);
        this.maxLevel = Math.max(0, Math.min(max - base, 31 - Integer.numberOfLeadingZeros(Math.max(this.width, this.height))));
        this.anisotropy = GL.getCapabilities().GL_EXT_texture_filter_anisotropic
            ? GL11.glGetTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT) : 0F;
        GL11.glGetTexParameterfv(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_BORDER_COLOR, this.border);
    }

    void apply(Texture target)
    {
        target.bind();
        target.setParameter(GL11.GL_TEXTURE_MIN_FILTER, this.minFilter);
        target.setParameter(GL11.GL_TEXTURE_MAG_FILTER, this.magFilter);
        target.setParameter(GL11.GL_TEXTURE_WRAP_S, this.wrapS);
        target.setParameter(GL11.GL_TEXTURE_WRAP_T, this.wrapT);
        target.setParameter(GL12.GL_TEXTURE_BASE_LEVEL, 0);
        target.setParameter(GL12.GL_TEXTURE_MAX_LEVEL, this.maxLevel);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MIN_LOD, this.minLod);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LOD, this.maxLod);
        GL11.glTexParameterf(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_LOD_BIAS, this.lodBias);
        GL11.glTexParameterfv(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_BORDER_COLOR, this.border);

        if (this.anisotropy > 0F)
        {
            GL11.glTexParameterf(GL11.GL_TEXTURE_2D, EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT, this.anisotropy);
        }

        if (this.maxLevel > 0 && this.minFilter != GL11.GL_NEAREST && this.minFilter != GL11.GL_LINEAR)
        {
            target.generateMipmap();
        }
        else
        {
            target.setParameter(GL30.GL_TEXTURE_MAX_LEVEL, 0);
        }
    }
}

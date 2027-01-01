package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.platform.PlatformGlyph;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.gui.font.glyphs.EmptyGlyph;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;

import org.lwjgl.opengl.GL11;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/**
 * The picture of a letter of any font, read back from a texture it is put in once: the game has no other way to ask for it.
 *
 * @param oversample how many of its pixels are in a pixel of the font
 * @param x the left side of the picture, and {@code y} its top, in pixels of the font
 */
record GlyphPixels(GlyphMask mask, float oversample, float x, float y)
{
    /** @return the picture, or {@code null} for a letter that draws nothing */
    static GlyphPixels read(GlyphInfo glyph)
    {
        GlyphPixels[] out = {null};

        glyph.bake((shape) ->
        {
            out[0] = read(shape);

            return EmptyGlyph.INSTANCE;
        });

        return out[0];
    }

    private static GlyphPixels read(SheetGlyphInfo shape)
    {
        int w = shape.getPixelWidth();
        int h = shape.getPixelHeight();

        if (w <= 0 || h <= 0)
        {
            return null;
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int packing = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        int row = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        int texture = TextureUtil.generateTextureId();
        boolean color = shape.isColored();
        ByteBuffer buffer = MemoryUtil.memAlloc(w * h * 4);

        try
        {
            TextureUtil.prepareImage(color ? NativeImage.InternalGlFormat.RGBA : NativeImage.InternalGlFormat.RED, texture, w, h);
            GlStateManager._bindTexture(texture);
            shape.upload(0, 0);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            float[] values = new float[w * h];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = (buffer.get(i * 4 + (color ? 3 : 0)) & 0xFF) / 255F;
            }

            return new GlyphPixels(new GlyphMask(w, h, values), shape.getOversample(), shape.getLeft(), PlatformGlyph.top(shape));
        }
        finally
        {
            MemoryUtil.memFree(buffer);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, packing);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, row);
            TextureUtil.releaseTextureId(texture);
            GlStateManager._bindTexture(previous);
        }
    }
}

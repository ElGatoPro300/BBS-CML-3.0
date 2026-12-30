package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.mixin.client.FontStorageAccessor;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.Glyph;
import net.minecraft.client.font.GlyphMetrics;
import net.minecraft.client.font.UploadableGlyph;
import net.minecraft.client.texture.GlTexture;

import com.mojang.blaze3d.opengl.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.TextureFormat;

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
    static GlyphPixels read(FontStorage storage, int codePoint)
    {
        Glyph glyph = find(storage, codePoint);

        if (glyph == null)
        {
            return null;
        }

        BakedGlyph blank = storage.getGlyphs(false).get(codePoint);
        GlyphPixels[] out = {null};

        glyph.bake(new Glyph.AbstractGlyphBaker()
        {
            @Override
            public BakedGlyph bake(GlyphMetrics metrics, UploadableGlyph shape)
            {
                out[0] = read(shape);

                return blank;
            }

            @Override
            public BakedGlyph getBlankGlyph()
            {
                return blank;
            }
        });

        return out[0];
    }

    /** The same one the game takes: the first font that has it. */
    private static Glyph find(FontStorage storage, int codePoint)
    {
        for (Font font : ((FontStorageAccessor) storage).bbs$getAvailableFonts())
        {
            Glyph glyph = font.getGlyph(codePoint);

            if (glyph != null)
            {
                return glyph;
            }
        }

        return null;
    }

    private static GlyphPixels read(UploadableGlyph shape)
    {
        int w = shape.getWidth();
        int h = shape.getHeight();

        if (w <= 0 || h <= 0)
        {
            return null;
        }

        int previous = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int packing = GL11.glGetInteger(GL11.GL_PACK_ALIGNMENT);
        int row = GL11.glGetInteger(GL11.GL_PACK_ROW_LENGTH);
        boolean color = shape.hasColor();
        GpuTexture texture = RenderSystem.getDevice().createTexture("BBS glyph", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC, color ? TextureFormat.RGBA8 : TextureFormat.RED8, w, h, 1, 1);
        ByteBuffer buffer = MemoryUtil.memAlloc(w * h * 4);

        try
        {
            shape.upload(0, 0, texture);
            GlStateManager._bindTexture(((GlTexture) texture).getGlId());
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            float[] values = new float[w * h];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = (buffer.get(i * 4 + (color ? 3 : 0)) & 0xFF) / 255F;
            }

            return new GlyphPixels(new GlyphMask(w, h, values), shape.getOversample(), shape.getXMin(), shape.getYMin());
        }
        finally
        {
            MemoryUtil.memFree(buffer);
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, packing);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, row);
            texture.close();
            GlStateManager._bindTexture(previous);
        }
    }
}

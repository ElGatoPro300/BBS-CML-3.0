package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.mixin.client.FontStorageAccessor;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.UnbakedGlyph;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.backend.opengl.GlStateManager;
import com.mojang.renderpearl.backend.opengl.GlTexture;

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
    static GlyphPixels read(FontSet storage, int codePoint)
    {
        UnbakedGlyph glyph = find(storage, codePoint);

        if (glyph == null)
        {
            return null;
        }

        BakedGlyph blank = storage.source(false).getGlyph(codePoint);
        GlyphPixels[] out = {null};

        glyph.bake(new UnbakedGlyph.Stitcher()
        {
            @Override
            public BakedGlyph stitch(GlyphInfo metrics, GlyphBitmap shape)
            {
                out[0] = read(shape);

                return blank;
            }

            @Override
            public BakedGlyph getMissing()
            {
                return blank;
            }
        });

        return out[0];
    }

    /** The same one the game takes: the first font that has it. */
    private static UnbakedGlyph find(FontSet storage, int codePoint)
    {
        for (GlyphProvider font : ((FontStorageAccessor) storage).bbs$getAvailableFonts())
        {
            UnbakedGlyph glyph = font.getGlyph(codePoint);

            if (glyph != null)
            {
                return glyph;
            }
        }

        return null;
    }

    private static GlyphPixels read(GlyphBitmap shape)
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
        boolean color = shape.isColored();
        GpuTexture texture = RenderSystem.getDevice().createTexture("BBS glyph", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC, color ? GpuFormat.RGBA8_UNORM : GpuFormat.R8_UNORM, w, h, 1, 1);
        ByteBuffer buffer = MemoryUtil.memAlloc(w * h * 4);

        try
        {
            shape.upload(0, 0, texture);
            GlStateManager._bindTexture(((GlTexture) texture).glId());
            GL11.glPixelStorei(GL11.GL_PACK_ALIGNMENT, 1);
            GL11.glPixelStorei(GL11.GL_PACK_ROW_LENGTH, 0);
            GL11.glGetTexImage(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, buffer);

            float[] values = new float[w * h];

            for (int i = 0; i < values.length; i++)
            {
                values[i] = (buffer.get(i * 4 + (color ? 3 : 0)) & 0xFF) / 255F;
            }

            return new GlyphPixels(new GlyphMask(w, h, values), shape.getOversample(), shape.getLeft(), shape.getTop());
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

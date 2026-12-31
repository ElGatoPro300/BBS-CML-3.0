package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.graphics.texture.Texture;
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

        boolean color = shape.isColored();
        GpuFormat format = color ? GpuFormat.RGBA8_UNORM : GpuFormat.R8_UNORM;
        ByteBuffer buffer = null;

        try (GpuTexture texture = RenderSystem.getDevice().createTexture("BBS glyph", GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_COPY_SRC, format, w, h, 1, 1))
        {
            shape.upload(0, 0, texture);
            buffer = Texture.bytesFromGpuTexture(texture);

            if (buffer == null)
            {
                return null;
            }

            float[] values = new float[w * h];
            int size = format.blockSize();

            /* The coverage is the last component: the alpha of a picture, or the only one there is */
            for (int i = 0; i < values.length; i++)
            {
                values[i] = (buffer.get(i * size + size - 1) & 0xFF) / 255F;
            }

            return new GlyphPixels(new GlyphMask(w, h, values), shape.getOversample(), shape.getLeft(), shape.getTop());
        }
        finally
        {
            MemoryUtil.memFree(buffer);
        }
    }
}

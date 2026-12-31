package mchorse.bbs_mod.client.font;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.font.TextAttribute;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

/** The space a font file wants between two letters, which the fonts of the game leave out. */
final class FontKerning
{
    private static final Logger LOGGER = LoggerFactory.getLogger(FontKerning.class);
    private static final float SIZE = 200F;
    private static final FontRenderContext CONTEXT = new FontRenderContext(null, true, true);

    private final Font font;
    private final float scale;
    private final Map<Long, Float> pairs = new HashMap<>();

    /** @param size how many pixels the em square of the font has in the game */
    FontKerning(File file, float size)
    {
        Font font = null;

        try
        {
            font = Font.createFont(Font.TRUETYPE_FONT, file).deriveFont(SIZE);
        }
        catch (Exception | LinkageError e)
        {
            LOGGER.warn("The kerning of the font '{}' can't be read", file.getName(), e);
        }

        this.font = font;
        this.scale = size / SIZE;
    }

    float between(int left, int right)
    {
        return this.font == null ? 0F : this.pairs.computeIfAbsent((long) left << 32 | right, (key) -> this.measure(left, right));
    }

    private float measure(int left, int right)
    {
        char[] pair = new StringBuilder().appendCodePoint(left).appendCodePoint(right).toString().toCharArray();
        GlyphVector shaped = this.font.deriveFont(Map.of(TextAttribute.KERNING, TextAttribute.KERNING_ON)).layoutGlyphVector(CONTEXT, pair, 0, pair.length, Font.LAYOUT_LEFT_TO_RIGHT);
        GlyphVector loose = this.font.createGlyphVector(CONTEXT, pair);

        /* A pair that becomes one glyph has nothing to say about two letters */
        if (shaped.getNumGlyphs() != 2 || loose.getNumGlyphs() != 2)
        {
            return 0F;
        }

        return (float) (shaped.getGlyphPosition(1).getX() - loose.getGlyphPosition(1).getX()) * this.scale;
    }
}

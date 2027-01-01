package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.font.FontSet;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;

import org.lwjgl.stb.STBTTFontinfo;
import org.lwjgl.stb.STBTruetype;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

/** Fonts made from a TTF or OTF file. */
public final class TrueTypeFonts
{
    private TrueTypeFonts()
    {}

    /**
     * @param buffer the file of the font, which the provider owns from now on
     * @throws IOException when it is not a font the game can read, and the buffer is still of who called
     */
    public static GlyphProvider load(ByteBuffer buffer, float size, float oversample) throws IOException
    {
        STBTTFontinfo information = STBTTFontinfo.malloc();

        try
        {
            if (!STBTruetype.stbtt_InitFont(information, buffer))
            {
                throw new IOException("Invalid TrueType font");
            }

            return new TrueTypeGlyphProvider(buffer, information, size, oversample, 0F, 0F, "");
        }
        catch (RuntimeException | IOException exception)
        {
            information.free();

            throw exception;
        }
    }

    /** Leaves the font as the only one of the set. */
    public static void use(FontSet storage, GlyphProvider font)
    {
        storage.reload(List.of(font));
    }
}

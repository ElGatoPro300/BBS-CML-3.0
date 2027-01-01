package mchorse.bbs_mod.platform;

import net.minecraft.client.gui.font.FontOption;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.providers.FreeTypeUtil;

import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.TrueTypeGlyphProvider;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;
import java.util.Set;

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
        synchronized (FreeTypeUtil.LIBRARY_LOCK)
        {
            FT_Face face = null;

            try (MemoryStack stack = MemoryStack.stackPush())
            {
                PointerBuffer pointer = stack.mallocPointer(1);

                FreeTypeUtil.assertError(FreeType.FT_New_Memory_Face(FreeTypeUtil.getLibrary(), buffer, 0L, pointer), "Initializing font face");
                face = FT_Face.create(pointer.get());

                String format = FreeType.FT_Get_Font_Format(face);

                if (!"TrueType".equals(format) && !"CFF".equals(format))
                {
                    throw new IOException("Font is not in TrueType or OpenType format, was " + format);
                }

                FreeTypeUtil.assertError(FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE), "Find unicode charmap");

                return new TrueTypeGlyphProvider(buffer, face, size, oversample, 0F, 0F, "");
            }
            catch (RuntimeException | IOException exception)
            {
                if (face != null)
                {
                    FreeType.FT_Done_Face(face);
                }

                throw exception;
            }
        }
    }

    /** Leaves the font as the only one of the set. */
    public static void use(FontSet storage, GlyphProvider font)
    {
        storage.reload(List.of(new GlyphProvider.Conditional(font, FontOption.Filter.ALWAYS_PASS)), Set.of());
    }
}

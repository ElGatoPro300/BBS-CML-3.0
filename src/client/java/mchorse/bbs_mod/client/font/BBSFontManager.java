package mchorse.bbs_mod.client.font;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.mixin.client.FontManagerAccessor;
import mchorse.bbs_mod.mixin.client.MinecraftClientFontAccessor;
import mchorse.bbs_mod.text.render.GlyphEffects;
import mchorse.bbs_mod.text.render.GlyphSidesCache;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.EffectGlyph;
import net.minecraft.client.font.Font;
import net.minecraft.client.font.FontFilterType;
import net.minecraft.client.font.FontManager;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.FreeTypeUtil;
import net.minecraft.client.font.GlyphBaker;
import net.minecraft.client.font.GlyphProvider;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.font.TrueTypeFont;
import net.minecraft.text.StyleSpriteSource;
import net.minecraft.util.Identifier;

import com.mojang.blaze3d.platform.TextureUtil;

import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.util.freetype.FT_Face;
import org.lwjgl.util.freetype.FreeType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Manages client typography sources from both external TTF/OTF files in assets/fonts
 * and built-in/resource-pack fonts registered in Minecraft's FontManager.
 */
public class BBSFontManager
{
    private static final Logger LOGGER = LoggerFactory.getLogger(BBSFontManager.class);
    private static final float TTF_SIZE = 11F;
    private static final float TTF_OVERSAMPLE = 8F;
    private static final long RECHECK_INTERVAL_MS = 2000L;

    private final Map<String, CachedFont> externalFonts = new HashMap<>();
    private final Set<String> missingExternalFonts = new HashSet<>();
    private final Map<Identifier, TextRenderer> builtinFonts = new HashMap<>();
    private final GlyphEffects effects = new GlyphEffects();
    private final GlyphSidesCache sides = new GlyphSidesCache();
    private FontStorage gameFont;

    /** The strokes and the shadows of the letters. */
    public GlyphEffects getEffects()
    {
        return this.effects;
    }

    /** The sides of the letters with thickness. */
    public GlyphSidesCache getSides()
    {
        FontStorage storage = this.getFontStorage("");

        /* The game makes its fonts again when the resource packs change, and the letters go to other places */
        if (storage != this.gameFont)
        {
            this.gameFont = storage;
            this.sides.clear();
        }

        return this.sides;
    }

    public File getFontsFolder()
    {
        return BBSMod.getAssetsPath("fonts");
    }

    public File ensureFontsFolder()
    {
        File folder = this.getFontsFolder();

        if (!folder.exists())
        {
            folder.mkdirs();
        }

        return folder;
    }

    public List<String> getAvailableFonts()
    {
        this.missingExternalFonts.clear();

        List<String> external = new ArrayList<>();
        File folder = this.getFontsFolder();

        if (folder.isDirectory())
        {
            File[] files = folder.listFiles((dir, name) -> this.isSupportedFontFile(name));

            if (files != null)
            {
                for (File file : files)
                {
                    String baseName = this.stripExtension(file.getName());

                    if (!baseName.isEmpty() && !external.contains(baseName))
                    {
                        external.add(baseName);
                    }
                }
            }
        }

        external.sort(String.CASE_INSENSITIVE_ORDER);

        List<String> builtin = new ArrayList<>();

        for (Identifier id : this.getBuiltinStorages().keySet())
        {
            if (StyleSpriteSource.DEFAULT.id().equals(id) || FontManager.MISSING_STORAGE_ID.equals(id))
            {
                continue;
            }

            builtin.add(id.toString());
        }

        builtin.sort(String.CASE_INSENSITIVE_ORDER);

        List<String> result = new ArrayList<>(external.size() + builtin.size());

        result.addAll(external);
        result.addAll(builtin);

        return result;
    }

    public TextRenderer getTextRenderer(String fontId)
    {
        return this.getTextRenderer(fontId, 1F);
    }

    /**
     * @param scale size of the glyphs of an external font, as a multiple of the default one; built-in fonts keep theirs
     */
    public TextRenderer getTextRenderer(String fontId, float scale)
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null)
        {
            return null;
        }

        if (fontId == null)
        {
            return client.textRenderer;
        }

        String trimmed = fontId.trim();

        if (trimmed.isEmpty())
        {
            return client.textRenderer;
        }

        if (trimmed.contains(":"))
        {
            TextRenderer builtin = this.getBuiltinTextRenderer(trimmed);

            if (builtin != null)
            {
                return builtin;
            }
        }

        TextRenderer external = this.getExternalTextRenderer(trimmed, scale);

        return external != null ? external : client.textRenderer;
    }

    /** Where the glyphs of a font are, or {@code null} before the game has its fonts. */
    public FontStorage getFontStorage(String fontId)
    {
        String trimmed = fontId == null ? "" : fontId.trim();

        if (trimmed.contains(":"))
        {
            FontStorage builtin = this.getBuiltinStorages().get(Identifier.tryParse(trimmed));

            if (builtin != null)
            {
                return builtin;
            }
        }
        else if (!trimmed.isEmpty() && this.getExternalTextRenderer(trimmed, 1F) != null)
        {
            return this.externalFonts.get(this.getKey(trimmed, 1F)).storage;
        }

        return this.getBuiltinStorages().get(StyleSpriteSource.DEFAULT.id());
    }

    /** The space between two letters of an external font, in pixels of the font at its own size; the fonts of the game have none. */
    public float getKerning(String fontId, int left, int right)
    {
        if (!this.isSmoothFont(fontId))
        {
            return 0F;
        }

        CachedFont cached = this.externalFonts.get(this.getKey(fontId.trim(), 1F));

        if (cached == null)
        {
            return 0F;
        }

        if (cached.kerning == null)
        {
            cached.kerning = new FontKerning(cached.file, TTF_SIZE);
        }

        return cached.kerning.between(left, right);
    }

    public FontRenderer getFontRenderer(String fontId)
    {
        FontRenderer renderer = new FontRenderer();

        renderer.setRenderer(this.getTextRenderer(fontId));

        return renderer;
    }

    public boolean isSmoothFont(String fontId)
    {
        if (fontId == null)
        {
            return false;
        }

        String trimmed = fontId.trim();

        if (trimmed.isEmpty() || trimmed.contains(":"))
        {
            return false;
        }

        return this.getExternalTextRenderer(trimmed, 1F) != null;
    }

    public void delete()
    {
        this.effects.clear();
        this.sides.clear();

        for (CachedFont cached : this.externalFonts.values())
        {
            cached.close();
        }

        this.externalFonts.clear();
        this.missingExternalFonts.clear();
        this.builtinFonts.clear();
    }

    private TextRenderer getBuiltinTextRenderer(String fontId)
    {
        Identifier id = Identifier.tryParse(fontId);

        if (id == null || StyleSpriteSource.DEFAULT.id().equals(id))
        {
            return null;
        }

        if (!this.getBuiltinStorages().containsKey(id))
        {
            return null;
        }

        return this.builtinFonts.computeIfAbsent(id, (targetId) -> this.createTextRenderer(() -> this.resolveBuiltinStorage(targetId)));
    }

    private TextRenderer getExternalTextRenderer(String fontName, float scale)
    {
        float size = Math.max(0.25F, Math.min(4F, scale));
        /* One renderer per size: the glyphs are rasterized at it */
        String key = this.getKey(fontName, size);
        long now = System.currentTimeMillis();
        CachedFont cached = this.externalFonts.get(key);

        if (cached != null)
        {
            if (now - cached.lastCheckedMs < RECHECK_INTERVAL_MS)
            {
                return cached.renderer;
            }

            cached.lastCheckedMs = now;

            if (cached.file.isFile() && cached.file.lastModified() == cached.lastModified)
            {
                return cached.renderer;
            }

            cached.close();
            this.sides.clear();
            this.externalFonts.remove(key);
        }
        else if (this.missingExternalFonts.contains(key))
        {
            return null;
        }

        File file = this.findExternalFontFile(fontName);

        if (file == null || !file.isFile())
        {
            this.missingExternalFonts.add(key);

            return null;
        }

        try
        {
            Identifier storageId = Identifier.of(BBSMod.MOD_ID, "custom_font/" + this.sanitizeIdentifierPath(key));
            FontStorage storage = this.createTrueTypeStorage(file, storageId, TTF_SIZE * size);
            TextRenderer renderer = this.createTextRenderer(() -> storage);

            this.externalFonts.put(key, new CachedFont(file, storage, renderer, file.lastModified(), now));
            this.missingExternalFonts.remove(key);

            return renderer;
        }
        catch (Exception e)
        {
            LOGGER.error("Failed to load custom font '{}'", file.getName(), e);
            this.missingExternalFonts.add(key);

            return null;
        }
    }

    private String getKey(String fontName, float size)
    {
        return fontName.toLowerCase(Locale.ROOT) + "@" + Math.round(size * 100F);
    }

    private File findExternalFontFile(String fontName)
    {
        File folder = this.getFontsFolder();

        if (!folder.isDirectory())
        {
            return null;
        }

        File[] files = folder.listFiles((dir, name) -> this.isSupportedFontFile(name) && this.stripExtension(name).equalsIgnoreCase(fontName));

        return files != null && files.length > 0 ? files[0] : null;
    }

    private boolean isSupportedFontFile(String name)
    {
        String lower = name.toLowerCase(Locale.ROOT);

        return lower.endsWith(".ttf") || lower.endsWith(".otf");
    }

    private String stripExtension(String name)
    {
        int dot = name.lastIndexOf('.');

        return dot > 0 ? name.substring(0, dot) : name;
    }

    private String sanitizeIdentifierPath(String key)
    {
        StringBuilder builder = new StringBuilder(key.length());

        for (int i = 0; i < key.length(); i++)
        {
            char c = key.charAt(i);

            if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-' || c == '.')
            {
                builder.append(c);
            }
            else
            {
                builder.append('_');
            }
        }

        return builder.length() == 0 ? "font" : builder.toString();
    }

    /* Version-specific Minecraft font adapter hooks (isolated for easy porting) */

    private FontStorage createTrueTypeStorage(File file, Identifier storageId, float size) throws IOException
    {
        ByteBuffer buffer = null;
        FT_Face face = null;
        TrueTypeFont trueTypeFont = null;

        try (InputStream stream = new FileInputStream(file))
        {
            buffer = TextureUtil.readResource(stream);
            buffer.flip();

            synchronized (FreeTypeUtil.LOCK)
            {
                try (MemoryStack stack = MemoryStack.stackPush())
                {
                    PointerBuffer pointer = stack.mallocPointer(1);

                    FreeTypeUtil.checkFatalError(
                        FreeType.FT_New_Memory_Face(FreeTypeUtil.initialize(), buffer, 0L, pointer),
                        "Initializing font face"
                    );
                    face = FT_Face.create(pointer.get());
                }

                String format = FreeType.FT_Get_Font_Format(face);

                if (!"TrueType".equals(format) && !"CFF".equals(format))
                {
                    throw new IOException("Font is not in TrueType or OpenType format, was " + format);
                }

                FreeTypeUtil.checkFatalError(
                    FreeType.FT_Select_Charmap(face, FreeType.FT_ENCODING_UNICODE),
                    "Find unicode charmap"
                );

                trueTypeFont = new TrueTypeFont(buffer, face, size, TTF_OVERSAMPLE, 0F, 0F, "");
                /* Ownership of buffer and face is now transferred to TrueTypeFont. */
                buffer = null;
                face = null;
            }

            FontStorage storage = new FontStorage(new GlyphBaker(MinecraftClient.getInstance().getTextureManager(), storageId));

            storage.setFonts(List.of(new Font.FontFilterPair(trueTypeFont, FontFilterType.FilterMap.NO_FILTER)), Set.of());

            return storage;
        }
        catch (Exception e)
        {
            if (trueTypeFont != null)
            {
                trueTypeFont.close();
            }
            else
            {
                synchronized (FreeTypeUtil.LOCK)
                {
                    if (face != null)
                    {
                        FreeType.FT_Done_Face(face);
                    }
                }

                MemoryUtil.memFree(buffer);
            }

            if (e instanceof IOException ioException)
            {
                throw ioException;
            }

            throw new IOException("Failed to initialize FreeType font", e);
        }
    }

    private Map<Identifier, FontStorage> getBuiltinStorages()
    {
        MinecraftClient client = MinecraftClient.getInstance();

        if (client == null)
        {
            return Collections.emptyMap();
        }

        FontManager manager = ((MinecraftClientFontAccessor) client).bbs$getFontManager();

        if (manager == null)
        {
            return Collections.emptyMap();
        }

        return ((FontManagerAccessor) manager).bbs$getFontStorages();
    }

    private TextRenderer createTextRenderer(Supplier<FontStorage> storageSupplier)
    {
        return new TextRenderer(new TextRenderer.GlyphsProvider()
        {
            @Override
            public GlyphProvider getGlyphs(StyleSpriteSource source)
            {
                return storageSupplier.get().getGlyphs(false);
            }

            @Override
            public EffectGlyph getRectangleGlyph()
            {
                return storageSupplier.get().getRectangleBakedGlyph();
            }
        });
    }

    private FontStorage resolveBuiltinStorage(Identifier targetId)
    {
        Map<Identifier, FontStorage> storages = this.getBuiltinStorages();
        FontStorage storage = storages.get(targetId);

        if (storage != null)
        {
            return storage;
        }

        FontStorage fallback = storages.get(StyleSpriteSource.DEFAULT.id());

        return fallback != null ? fallback : storages.values().iterator().next();
    }

    private static final class CachedFont
    {
        private final File file;
        private final FontStorage storage;
        private final TextRenderer renderer;
        private final long lastModified;
        private long lastCheckedMs;
        private FontKerning kerning;

        private CachedFont(File file, FontStorage storage, TextRenderer renderer, long lastModified, long lastCheckedMs)
        {
            this.file = file;
            this.storage = storage;
            this.renderer = renderer;
            this.lastModified = lastModified;
            this.lastCheckedMs = lastCheckedMs;
        }

        private void close()
        {
            this.storage.close();
        }
    }
}

package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The letters of a font grown by a width and blurred, each one made the first time it is drawn. */
final class GlyphEffectAtlas implements AutoCloseable
{
    /** The side of an atlas of the game. A letter that would not fit gets fewer pixels. */
    private static final int LIMIT = 254;
    private static final float DETAIL = 8F;
    /** A soft edge needs few pixels: how many there are over it. */
    private static final float SOFT_DETAIL = 16F;

    long used;

    private final FontSet source;
    private final float grow;
    private final float blur;
    private final String name;
    private final Map<Integer, BakedGlyph> glyphs = new HashMap<>();
    private final List<Identifier> ids = new ArrayList<>();
    private final List<FontTexture> textures = new ArrayList<>();

    GlyphEffectAtlas(FontSet source, float grow, float blur, String name)
    {
        this.source = source;
        this.grow = grow;
        this.blur = blur;
        this.name = name;
    }

    /** @return the letter, or {@code null} when it draws nothing */
    BakedGlyph get(int codePoint)
    {
        if (!this.glyphs.containsKey(codePoint))
        {
            this.glyphs.put(codePoint, this.create(codePoint));
        }

        return this.glyphs.get(codePoint);
    }

    private BakedGlyph create(int codePoint)
    {
        GlyphPixels pixels = GlyphPixels.read(this.source, codePoint);

        if (pixels == null)
        {
            return null;
        }

        float reach = this.grow + this.blur;
        float side = Math.max(pixels.mask().width, pixels.mask().height) / pixels.oversample() + reach * 2F;
        float detail = Math.min(DETAIL, (LIMIT - 4F) / side);

        if (this.blur > 0F)
        {
            detail = Math.min(detail, Math.max(1F, SOFT_DETAIL / this.blur));
        }

        int border = (int) Math.ceil(reach * detail) + 1;
        GlyphMask mask = pixels.mask().resize(detail / pixels.oversample(), border).grow(this.grow * detail).blur(this.blur * detail);

        return this.bake(this.source.source(false).getGlyph(codePoint).info(), new Picture(mask, detail, pixels.x() - border / detail, pixels.y() - border / detail));
    }

    private BakedGlyph bake(GlyphInfo metrics, Picture picture)
    {
        for (FontTexture texture : this.textures)
        {
            BakedGlyph renderer = texture.add(metrics, picture);

            if (renderer != null)
            {
                return renderer;
            }
        }

        Identifier id = Identifier.fromNamespaceAndPath(BBSMod.MOD_ID, "text_effect/" + this.name + "/" + this.textures.size());
        RenderType layer = createLayer(id, this.blur > 0F);
        FontTexture texture = new FontTexture(id::toString, new GlyphRenderTypes(layer, layer, layer, BBSShaders.textSoftGuiPipeline), true);

        this.ids.add(id);
        this.textures.add(texture);
        Minecraft.getInstance().getTextureManager().register(id, texture);

        return texture.add(metrics, picture);
    }

    private static RenderType createLayer(Identifier texture, boolean soft)
    {
        /* Nothing is hidden behind a soft edge */
        return RenderType.create("bbs_text_effect", RenderSetup.builder(soft ? BBSShaders.textSoftBlurPipeline : BBSShaders.textSoftPipeline)
            .withTexture("Sampler0", texture, () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR))
            .useLightmap()
            .sortOnUpload()
            .createRenderSetup()
        );
    }

    @Override
    public void close()
    {
        this.ids.forEach(Minecraft.getInstance().getTextureManager()::release);
        this.ids.clear();
        this.textures.clear();
        this.glyphs.clear();
    }

    /** White, with the coverage as its alpha. */
    private record Picture(GlyphMask mask, float detail, float x, float y) implements GlyphBitmap
    {
        @Override
        public int getPixelWidth()
        {
            return this.mask.width;
        }

        @Override
        public int getPixelHeight()
        {
            return this.mask.height;
        }

        @Override
        public void upload(int x, int y, GpuTexture texture)
        {
            try (NativeImage image = new NativeImage(NativeImage.Format.RGBA, this.mask.width, this.mask.height, false))
            {
                for (int i = 0; i < this.mask.values.length; i++)
                {
                    image.setPixel(i % this.mask.width, i / this.mask.width, Math.round(this.mask.values[i] * 255F) << 24 | 0xFFFFFF);
                }

                RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image, 0, 0, x, y, this.mask.width, this.mask.height, 0, 0);
            }
        }

        @Override
        public boolean isColored()
        {
            return true;
        }

        @Override
        public float getOversample()
        {
            return this.detail;
        }

        @Override
        public float getBearingLeft()
        {
            return this.x;
        }

        @Override
        public float getBearingTop()
        {
            return 7F - this.y;
        }
    }
}

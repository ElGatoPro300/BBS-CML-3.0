package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.BakedGlyph;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.GlyphAtlasTexture;
import net.minecraft.client.font.GlyphMetrics;
import net.minecraft.client.font.TextRenderLayerSet;
import net.minecraft.client.font.UploadableGlyph;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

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

    private final FontStorage source;
    private final float grow;
    private final float blur;
    private final String name;
    private final Map<Integer, BakedGlyph> glyphs = new HashMap<>();
    private final List<Identifier> ids = new ArrayList<>();
    private final List<GlyphAtlasTexture> textures = new ArrayList<>();

    GlyphEffectAtlas(FontStorage source, float grow, float blur, String name)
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

        return this.bake(this.source.getGlyphs(false).get(codePoint).getMetrics(), new Picture(mask, detail, pixels.x() - border / detail, pixels.y() - border / detail));
    }

    private BakedGlyph bake(GlyphMetrics metrics, Picture picture)
    {
        for (GlyphAtlasTexture texture : this.textures)
        {
            BakedGlyph renderer = texture.bake(metrics, picture);

            if (renderer != null)
            {
                return renderer;
            }
        }

        Identifier id = Identifier.of(BBSMod.MOD_ID, "text_effect/" + this.name + "/" + this.textures.size());
        RenderLayer layer = createLayer(id, this.blur > 0F);
        GlyphAtlasTexture texture = new GlyphAtlasTexture(id::toString, new TextRenderLayerSet(layer, layer, layer, BBSShaders.textSoftGuiPipeline), true);

        this.ids.add(id);
        this.textures.add(texture);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);

        return texture.bake(metrics, picture);
    }

    private static RenderLayer createLayer(Identifier texture, boolean soft)
    {
        /* Nothing is hidden behind a soft edge */
        return RenderLayer.of("bbs_text_effect", RenderSetup.builder(soft ? BBSShaders.textSoftBlurPipeline : BBSShaders.textSoftPipeline)
            .texture("Sampler0", texture, () -> RenderSystem.getSamplerCache().get(FilterMode.LINEAR))
            .useLightmap()
            .translucent()
            .build()
        );
    }

    @Override
    public void close()
    {
        this.ids.forEach(MinecraftClient.getInstance().getTextureManager()::destroyTexture);
        this.ids.clear();
        this.textures.clear();
        this.glyphs.clear();
    }

    /** White, with the coverage as its alpha. */
    private record Picture(GlyphMask mask, float detail, float x, float y) implements UploadableGlyph
    {
        @Override
        public int getWidth()
        {
            return this.mask.width;
        }

        @Override
        public int getHeight()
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
                    image.setColorArgb(i % this.mask.width, i / this.mask.width, Math.round(this.mask.values[i] * 255F) << 24 | 0xFFFFFF);
                }

                RenderSystem.getDevice().createCommandEncoder().writeToTexture(texture, image, 0, 0, x, y, this.mask.width, this.mask.height, 0, 0);
            }
        }

        @Override
        public boolean hasColor()
        {
            return true;
        }

        @Override
        public float getOversample()
        {
            return this.detail;
        }

        @Override
        public float getBearingX()
        {
            return this.x;
        }

        @Override
        public float getAscent()
        {
            return 7F - this.y;
        }
    }
}

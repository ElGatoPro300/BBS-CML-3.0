package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.EmptyGlyphRenderer;
import net.minecraft.client.font.FontStorage;
import net.minecraft.client.font.GlyphAtlasTexture;
import net.minecraft.client.font.GlyphRenderer;
import net.minecraft.client.font.RenderableGlyph;
import net.minecraft.client.font.TextRenderLayerSet;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderPhase;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.util.Identifier;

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
    private final Map<Integer, GlyphRenderer> glyphs = new HashMap<>();
    private final List<Identifier> ids = new ArrayList<>();
    private final List<GlyphAtlasTexture> textures = new ArrayList<>();

    GlyphEffectAtlas(FontStorage source, float grow, float blur, String name)
    {
        this.source = source;
        this.grow = grow;
        this.blur = blur;
        this.name = name;
    }

    GlyphRenderer get(int codePoint)
    {
        return this.glyphs.computeIfAbsent(codePoint, this::create);
    }

    private GlyphRenderer create(int codePoint)
    {
        GlyphPixels pixels = GlyphPixels.read(this.source.getGlyph(codePoint, false));

        if (pixels == null)
        {
            return EmptyGlyphRenderer.INSTANCE;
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

        return this.bake(new Picture(mask, detail, pixels.x() - border / detail, pixels.y() - border / detail));
    }

    private GlyphRenderer bake(Picture picture)
    {
        for (GlyphAtlasTexture texture : this.textures)
        {
            GlyphRenderer renderer = texture.getGlyphRenderer(picture);

            if (renderer != null)
            {
                return renderer;
            }
        }

        Identifier id = Identifier.of(BBSMod.MOD_ID, "text_effect/" + this.name + "/" + this.textures.size());
        RenderLayer layer = createLayer(id, this.blur > 0F);
        GlyphAtlasTexture texture = new GlyphAtlasTexture(new TextRenderLayerSet(layer, layer, layer), true);

        this.ids.add(id);
        this.textures.add(texture);
        MinecraftClient.getInstance().getTextureManager().registerTexture(id, texture);

        GlyphRenderer renderer = texture.getGlyphRenderer(picture);

        return renderer == null ? EmptyGlyphRenderer.INSTANCE : renderer;
    }

    private static RenderLayer createLayer(Identifier texture, boolean soft)
    {
        return RenderLayer.of("bbs_text_effect", VertexFormats.POSITION_COLOR_TEXTURE_LIGHT, VertexFormat.DrawMode.QUADS, 1536, false, true,
            RenderLayer.MultiPhaseParameters.builder()
                .program(new RenderPhase.ShaderProgram(GlyphEffectAtlas::getProgram))
                .texture(new RenderPhase.Texture(texture, true, false))
                .transparency(RenderPhase.TRANSLUCENT_TRANSPARENCY)
                .lightmap(RenderPhase.ENABLE_LIGHTMAP)
                /* Nothing is hidden behind a soft edge */
                .writeMaskState(soft ? RenderPhase.COLOR_MASK : RenderPhase.ALL_MASK)
                .build(false)
        );
    }

    /** A shader pack only knows the program of the game, which leaves the faintest part of a soft edge out. */
    private static ShaderProgram getProgram()
    {
        return VanillaFormColorPass.usesPack() ? GameRenderer.getRenderTypeTextProgram() : BBSShaders.getTextSoft();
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
    private record Picture(GlyphMask mask, float detail, float x, float y) implements RenderableGlyph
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
        public void upload(int x, int y)
        {
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, this.mask.width, this.mask.height, false);

            for (int i = 0; i < this.mask.values.length; i++)
            {
                image.setColor(i % this.mask.width, i / this.mask.width, Math.round(this.mask.values[i] * 255F) << 24 | 0xFFFFFF);
            }

            /* The upload lets the image go */
            image.upload(0, x, y, true);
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

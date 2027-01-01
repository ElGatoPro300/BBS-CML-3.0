package mchorse.bbs_mod.text.render;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.BBSShaders;
import mchorse.bbs_mod.effects.color.render.VanillaFormColorPass;
import mchorse.bbs_mod.text.style.GlyphMask;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EmptyGlyph;
import net.minecraft.client.renderer.CoreShaders;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.TriState;

import com.mojang.blaze3d.font.SheetGlyphInfo;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;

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
    private final List<ResourceLocation> ids = new ArrayList<>();
    private final List<FontTexture> textures = new ArrayList<>();

    GlyphEffectAtlas(FontSet source, float grow, float blur, String name)
    {
        this.source = source;
        this.grow = grow;
        this.blur = blur;
        this.name = name;
    }

    BakedGlyph get(int codePoint)
    {
        return this.glyphs.computeIfAbsent(codePoint, this::create);
    }

    private BakedGlyph create(int codePoint)
    {
        GlyphPixels pixels = GlyphPixels.read(this.source.getGlyphInfo(codePoint, false));

        if (pixels == null)
        {
            return EmptyGlyph.INSTANCE;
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

    private BakedGlyph bake(Picture picture)
    {
        for (FontTexture texture : this.textures)
        {
            BakedGlyph renderer = texture.add(picture);

            if (renderer != null)
            {
                return renderer;
            }
        }

        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(BBSMod.MOD_ID, "text_effect/" + this.name + "/" + this.textures.size());
        RenderType layer = createLayer(id, this.blur > 0F);
        FontTexture texture = new FontTexture(new GlyphRenderTypes(layer, layer, layer), true);

        this.ids.add(id);
        this.textures.add(texture);
        Minecraft.getInstance().getTextureManager().register(id, texture);

        BakedGlyph renderer = texture.add(picture);

        return renderer == null ? EmptyGlyph.INSTANCE : renderer;
    }

    private static RenderType createLayer(ResourceLocation texture, boolean soft)
    {
        return RenderType.create("bbs_text_effect", DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP, VertexFormat.Mode.QUADS, 1536, false, true,
            RenderType.CompositeState.builder()
                .setShaderState(new SoftProgram())
                .setTextureState(new RenderStateShard.TextureStateShard(texture, TriState.TRUE, false))
                .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                .setLightmapState(RenderStateShard.LIGHTMAP)
                /* Nothing is hidden behind a soft edge */
                .setWriteMaskState(soft ? RenderStateShard.COLOR_WRITE : RenderStateShard.COLOR_DEPTH_WRITE)
                .createCompositeState(false)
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

    /** A shader pack only knows the program of the game, which leaves the faintest part of a soft edge out. */
    private static final class SoftProgram extends RenderStateShard.ShaderStateShard
    {
        private SoftProgram()
        {
            super(BBSShaders.TEXT_SOFT_KEY);
        }

        @Override
        public void setupRenderState()
        {
            RenderSystem.setShader(VanillaFormColorPass.usesPack() ? CoreShaders.RENDERTYPE_TEXT : BBSShaders.TEXT_SOFT_KEY);
        }
    }

    /** White, with the coverage as its alpha. */
    private record Picture(GlyphMask mask, float detail, float x, float y) implements SheetGlyphInfo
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
        public void upload(int x, int y)
        {
            NativeImage image = new NativeImage(NativeImage.Format.RGBA, this.mask.width, this.mask.height, false);

            for (int i = 0; i < this.mask.values.length; i++)
            {
                image.setPixel(i % this.mask.width, i / this.mask.width, Math.round(this.mask.values[i] * 255F) << 24 | 0xFFFFFF);
            }

            /* The upload lets the image go */
            image.upload(0, x, y, true);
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
